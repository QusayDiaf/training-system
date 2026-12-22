package server.service;

import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.entity.Enrollment;
import server.entity.TechnicalWorkshop;
import server.entity.TrainingCourse;
import server.exception.CourseCapacityFullException;
import server.exception.PrerequisiteMissingException;
import server.exception.RegistrationClosedException;
import server.exception.TraineeAlreadyEnrolledException;
import server.exception.UnauthorizedActionException;
import server.security.SessionContext;
import server.security.SessionManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * اختبار تزامن ومعاملات وصلاحيات مستقل (Pure Java 21 بدون اعتماد على JUnit).
 * يغطي:
 * 1) سباق المقعد الأخير (Last-Seat Race) بين 10 خيوط متزامنة + قائمة الانتظار FIFO + الإلغاء والترقية.
 * 2) التحقق من المتطلبات السابقة بحالة COMPLETED.
 * 3) منع التكرار وإعادة التسجيل بعد CANCELLED.
 * 4) منع غير الطلاب من التسجيل الشخصي.
 * 5) التراجع الذري (rollback داخل المعاملة قبل commit) وعدم تسريب حالة إلى الذاكرة أو عداد المقاعد.
 * 6) تعدد الصفات (طالب + أستاذ + مشرف) ومشرف فقط (بدون ملف طالب/أستاذ).
 * 7) سحب صلاحية الإدارة من جدول admins أثناء نفس الجلسة (في كل من EnrollmentService و CourseService).
 * 8) استقلال الكورسات المختلفة وعدم تسلسلها خلف قفل عام واحد.
 * 9) فحص انتهاء الجلسة الزمني (TTL / idle timeout).
 * 10) فحص نافذة التسجيل بعد اكتساب القفل.
 */
public final class EnrollmentServiceConcurrencyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 22, 12, 0);
    private static final Clock FIXED_CLOCK = Clock.fixed(
            NOW.atZone(ZoneId.systemDefault()).toInstant(),
            ZoneId.systemDefault()
    );

    public static void main(String[] args) throws Exception {
        testLastSeatRaceAndWaitlistAndPromotion();
        testPrerequisiteCheck();
        testReEnrollmentAfterCancelAndDuplicatePrevention();
        testSessionRoleEnforcementAndCapacityFull();
        testTransactionRollbackInsideCallbackDoesNotLeakState();
        testMultiRoleAndAdminOnlySessions();
        testAdminRevocationDuringActiveSession();
        testDifferentCoursesDoNotBlockEachOther();
        testSessionExpirationEnforcement();
        testRegistrationWindowCheckedAfterLock();
        System.out.println("ALL_TESTS_PASSED (10/10)");
    }

    private static void testLastSeatRaceAndWaitlistAndPromotion() throws Exception {
        InMemoryBackend backend = new InMemoryBackend();
        long courseId = 100L;
        backend.addCourse(new TechnicalWorkshop(
                courseId, "Java 21 Concurrency Workshop", 1L, 1,
                NOW.minusDays(1), NOW.plusDays(2), NOW.plusDays(3), NOW.plusDays(5), true
        ));

        SessionManager sessionManager = new SessionManager();
        int contenders = 10;
        List<SessionContext> sessions = new ArrayList<>();
        for (int i = 1; i <= contenders; i++) {
            long studentId = i;
            backend.addStudent(studentId, "Student " + studentId);
            sessions.add(sessionManager.createSession(
                    1000L + studentId, "s" + studentId + "@example.com", studentId, null, false
            ));
        }

        CourseLockRegistry lockRegistry = new CourseLockRegistry();
        EnrollmentQueueManager queueManager = new EnrollmentQueueManager();
        EnrollmentService service = new EnrollmentService(
                lockRegistry, queueManager, backend, backend, FIXED_CLOCK
        );

        CountDownLatch ready = new CountDownLatch(contenders);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        List<Future<EnrollmentService.EnrollmentOutcome>> futures = new ArrayList<>();

        for (SessionContext session : sessions) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return service.enroll(session, courseId);
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS), "انتظار جاهزية الخيوط انتهى");
        start.countDown();

        int enrolledCount = 0;
        int waitlistedCount = 0;
        long enrolledStudentId = -1;
        Set<Integer> waitlistPositions = new HashSet<>();

        for (Future<EnrollmentService.EnrollmentOutcome> future : futures) {
            EnrollmentService.EnrollmentOutcome outcome = future.get(5, TimeUnit.SECONDS);
            if (outcome.outcomeType() == EnrollmentService.EnrollmentOutcomeType.ENROLLED) {
                enrolledCount++;
                enrolledStudentId = outcome.enrollment().studentId();
            } else {
                waitlistedCount++;
                waitlistPositions.add(outcome.waitlistPosition());
            }
        }
        pool.shutdown();

        assertEquals(1, enrolledCount, "يجب قبول طالب واحد فقط للمقعد الأخير");
        assertEquals(contenders - 1, waitlistedCount, "يجب إدراج الباقين في قائمة الانتظار");
        assertEquals(contenders - 1, waitlistPositions.size(), "يجب أن تكون مواقع قائمة الانتظار فريدة");
        assertEquals(contenders - 1, queueManager.size(courseId), "حجم الطابور بالذاكرة يجب أن يطابق التخزين");
        assertEquals(Optional.of(0), queueManager.getAvailableSeats(courseId), "المقاعد المتاحة بالذاكرة يجب أن تكون 0");

        long expectedFirstPromoted = backend.findFirstWaitlistedStudentId(courseId);
        SessionContext winnerSession = sessions.get((int) enrolledStudentId - 1);

        EnrollmentService.CancellationOutcome cancelOutcome = service.cancelEnrollment(winnerSession, courseId);
        assertTrue(cancelOutcome.cancelledEnrollment() != null, "يجب إرجاع سجل الإلغاء");
        assertEquals(Enrollment.Status.CANCELLED.name(), cancelOutcome.cancelledEnrollment().status(),
                "حالة التسجيل الملغى يجب أن تكون CANCELLED");
        assertTrue(cancelOutcome.promotedEnrollment() != null, "يجب ترقية أول طالب في قائمة الانتظار");
        assertEquals(expectedFirstPromoted, cancelOutcome.promotedEnrollment().studentId(),
                "الترقية يجب أن تحترم ترتيب id تصاعدياً");
        assertEquals(contenders - 2, queueManager.size(courseId), "يجب أن ينقص حجم الطابور بعد الترقية");
        assertEquals(Optional.of(0), queueManager.getAvailableSeats(courseId), "مع الترقية يبقى المتاح 0");
    }

    private static void testPrerequisiteCheck() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(10L, 5));
        backend.addCourse(openCourse(20L, 5));
        backend.addPrerequisite(20L, 10L);
        backend.addStudent(1L, "Sara Ali");

        SessionContext studentSession = new SessionManager().createSession(
                50L, "sara@example.com", 1L, null, false
        );

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), new EnrollmentQueueManager(), backend, backend, FIXED_CLOCK
        );

        boolean threw = false;
        try {
            service.enroll(studentSession, 20L);
        } catch (PrerequisiteMissingException ex) {
            threw = true;
            assertEquals(List.of(10L), ex.getMissingCourseIds(), "يجب إرجاع قائمة المتطلبات الناقصة");
        }
        assertTrue(threw, "يجب رفض التسجيل عند غياب المتطلب السابق بحالة COMPLETED");

        backend.markCompleted(10L, 1L);
        EnrollmentService.EnrollmentOutcome outcome = service.enroll(studentSession, 20L);
        assertEquals(EnrollmentService.EnrollmentOutcomeType.ENROLLED, outcome.outcomeType(),
                "يجب قبول التسجيل بعد إكمال المتطلب السابق بحالة COMPLETED");
    }

    private static void testReEnrollmentAfterCancelAndDuplicatePrevention() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(30L, 2));
        backend.addStudent(7L, "Omar Khaled");

        SessionContext session = new SessionManager().createSession(
                70L, "omar@example.com", 7L, null, false
        );

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), new EnrollmentQueueManager(), backend, backend, FIXED_CLOCK
        );

        service.enroll(session, 30L);

        boolean duplicateBlocked = false;
        try {
            service.enroll(session, 30L);
        } catch (TraineeAlreadyEnrolledException ex) {
            duplicateBlocked = true;
        }
        assertTrue(duplicateBlocked, "يجب منع التسجيل المكرر لحالة ENROLLED");

        service.cancelEnrollment(session, 30L);
        EnrollmentService.EnrollmentOutcome reEnrolled = service.enroll(session, 30L);
        assertEquals(EnrollmentService.EnrollmentOutcomeType.ENROLLED, reEnrolled.outcomeType(),
                "يجب السماح بإعادة التسجيل بعد CANCELLED");
    }

    private static void testSessionRoleEnforcementAndCapacityFull() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(40L, 1));
        backend.addStudent(1L, "Student One");
        backend.addStudent(2L, "Student Two");

        SessionManager sm = new SessionManager();
        SessionContext instructorOnly = sm.createSession(99L, "inst@example.com", null, 1L, false);
        SessionContext s1 = sm.createSession(101L, "s1@example.com", 1L, null, false);
        SessionContext s2 = sm.createSession(102L, "s2@example.com", 2L, null, false);

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), new EnrollmentQueueManager(), backend, backend, FIXED_CLOCK
        );

        boolean unauthorized = false;
        try {
            service.enroll(instructorOnly, 40L);
        } catch (UnauthorizedActionException ex) {
            unauthorized = true;
        }
        assertTrue(unauthorized, "يجب منع من لا يملك ملف طالب من التسجيل");

        service.enrollOrThrowWhenFull(s1, 40L);
        boolean fullThrown = false;
        try {
            service.enrollOrThrowWhenFull(s2, 40L);
        } catch (CourseCapacityFullException ex) {
            fullThrown = true;
        }
        assertTrue(fullThrown, "يجب رمي CourseCapacityFullException عند امتلاء السعة بدون انتظار");
    }

    private static void testTransactionRollbackInsideCallbackDoesNotLeakState() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(50L, 1));
        backend.addStudent(1L, "First");
        backend.addStudent(2L, "Second");

        SessionManager sessionManager = new SessionManager();
        SessionContext s1 = sessionManager.createSession(1L, "1@ex.com", 1L, null, false);
        SessionContext s2 = sessionManager.createSession(2L, "2@ex.com", 2L, null, false);

        EnrollmentQueueManager queueManager = new EnrollmentQueueManager();
        AtomicInteger txAttempts = new AtomicInteger(0);

        // حقن الفشل داخل المعاملة قبل commit حتى يُختبر التراجع الحقيقي للتخزين والذاكرة معاً
        EnrollmentService.TransactionRunner failingRunner = new EnrollmentService.TransactionRunner() {
            @Override
            public <T> T executeInTransaction(EnrollmentService.TransactionCallback<T> callback) {
                if (txAttempts.incrementAndGet() == 2) {
                    return backend.executeInTransaction(tx -> {
                        callback.apply(tx);
                        throw new RuntimeException("Simulated DB failure before commit");
                    });
                }
                return backend.executeInTransaction(callback);
            }
        };

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), queueManager, backend, failingRunner, FIXED_CLOCK
        );

        service.enroll(s1, 50L);
        assertEquals(Optional.of(0), queueManager.getAvailableSeats(50L), "المتاح يجب أن يكون 0 بعد تسجيل الأول");

        boolean failed = false;
        try {
            service.enroll(s2, 50L);
        } catch (RuntimeException ex) {
            failed = true;
        }
        assertTrue(failed, "يجب أن يخرج استثناء فشل المعاملة");
        assertEquals(0, queueManager.size(50L), "يجب ألا تتسرب تذكرة للذاكرة عند rollback");
        assertEquals(0, backend.countWaitlist(50L), "يجب أن يُتراجع عن صف الانتظار في التخزين أيضاً");
        assertEquals(Optional.of(0), queueManager.getAvailableSeats(50L), "عداد المقاعد يجب أن يبقى 0");
    }

    private static void testMultiRoleAndAdminOnlySessions() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(60L, 2));
        backend.addStudent(7L, "Multi Role User");
        backend.addStudent(42L, "Target Student");
        backend.grantAdmin(15L);
        backend.grantAdmin(200L);

        SessionManager sm = new SessionManager();
        SessionContext multiRole = sm.createSession(15L, "multi@example.com", 7L, 9L, true);
        SessionContext adminOnly = sm.createSession(200L, "admin@example.com", null, null, true);
        SessionContext target = sm.createSession(420L, "target@example.com", 42L, null, false);

        assertTrue(multiRole.isStudent() && multiRole.isInstructor() && multiRole.isAdmin(),
                "يجب أن يدعم الحساب الواحد الصفات الثلاث معاً");
        assertTrue(!adminOnly.isStudent() && !adminOnly.isInstructor() && adminOnly.isAdmin(),
                "مشرف فقط يقبل null لملفي الطالب والأستاذ");

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), new EnrollmentQueueManager(), backend, backend, FIXED_CLOCK
        );

        // التسجيل الشخصي للمستخدم متعدد الصفات يستخدم studentId=7 وليس userId=15
        EnrollmentService.EnrollmentOutcome selfEnroll = service.enroll(multiRole, 60L);
        assertEquals(7L, selfEnroll.enrollment().studentId(), "يجب استخدام studentId وليس userId");

        // مشرف فقط لا يستطيع التسجيل لنفسه كطالب
        boolean adminSelfEnrollBlocked = false;
        try {
            service.enroll(adminOnly, 60L);
        } catch (UnauthorizedActionException ex) {
            adminSelfEnrollBlocked = true;
        }
        assertTrue(adminSelfEnrollBlocked, "المشرف فقط لا يملك ملف طالب للتسجيل الشخصي");

        // المشرف فقط يمكنه إلغاء تسجيل طالب مستهدف
        service.enroll(target, 60L);
        EnrollmentService.CancellationOutcome adminCancel = service.cancelEnrollmentByAdmin(adminOnly, 60L, 42L);
        assertEquals(Enrollment.Status.CANCELLED.name(), adminCancel.cancelledEnrollment().status(),
                "المشرف المعتمد يستطيع الإلغاء الإداري");
    }

    private static void testAdminRevocationDuringActiveSession() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(new TechnicalWorkshop(
                70L, "Security Course", 9L, 5,
                NOW.minusDays(1), NOW.plusDays(2), NOW.plusDays(3), NOW.plusDays(5), true
        ));
        backend.addCourse(new TechnicalWorkshop(
                71L, "Other Instructor Course", 99L, 5,
                NOW.minusDays(1), NOW.plusDays(2), NOW.plusDays(3), NOW.plusDays(5), true
        ));
        backend.addStudent(7L, "Dual User");
        backend.addStudent(42L, "Other Student");
        backend.grantAdmin(15L);

        SessionContext session = new SessionManager().createSession(15L, "dual@example.com", 7L, 9L, true);
        SessionContext otherStudent = new SessionManager().createSession(420L, "s42@example.com", 42L, null, false);

        EnrollmentService enrollmentService = new EnrollmentService(
                new CourseLockRegistry(), new EnrollmentQueueManager(), backend, backend, FIXED_CLOCK
        );
        CourseService courseService = new CourseService(backend, FIXED_CLOCK);

        enrollmentService.enroll(otherStudent, 70L);
        enrollmentService.enroll(otherStudent, 71L);

        // قبل سحب الإدارة: يمكنه استعراض كشف كورس أستاذ آخر
        assertEquals(1, courseService.listCourseRoster(session, 71L).size(),
                "المشرف الحالي يمكنه استعراض كشف غيره");

        // سحب صلاحية الإدارة أثناء بقاء الجلسة مفتوحة
        backend.revokeAdmin(15L);

        // 1) يجب رفض الإلغاء الإداري فوراً
        boolean cancelDenied = false;
        try {
            enrollmentService.cancelEnrollmentByAdmin(session, 70L, 42L);
        } catch (UnauthorizedActionException ex) {
            cancelDenied = true;
        }
        assertTrue(cancelDenied, "بعد سحب الإدارة يجب رفض cancelEnrollmentByAdmin حتى لو كانت الجلسة القديمة isAdmin=true");

        // 2) يجب رفض كشف كورس أستاذ آخر فوراً
        boolean rosterDenied = false;
        try {
            courseService.listCourseRoster(session, 71L);
        } catch (UnauthorizedActionException ex) {
            rosterDenied = true;
        }
        assertTrue(rosterDenied, "بعد سحب الإدارة يجب رفض استعراض كشف غيره");

        // 3) لكنه يحتفظ برؤية كشف كورسه (instructorId = 9) والتسجيل لنفسه (studentId = 7)
        assertEquals(1, courseService.listCourseRoster(session, 70L).size(),
                "الأستاذ يحتفظ برؤية كشف كورسه بعد سحب الإدارة");
        EnrollmentService.EnrollmentOutcome selfEnroll = enrollmentService.enroll(session, 71L);
        assertEquals(7L, selfEnroll.enrollment().studentId(),
                "الطالب يحتفظ بحق التسجيل الشخصي بعد سحب الإدارة");
    }

    private static void testDifferentCoursesDoNotBlockEachOther() throws Exception {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(80L, 2));
        backend.addCourse(openCourse(81L, 2));
        backend.addStudent(1L, "A");
        backend.addStudent(2L, "B");

        SessionManager sm = new SessionManager();
        SessionContext s1 = sm.createSession(1L, "a@example.com", 1L, null, false);
        SessionContext s2 = sm.createSession(2L, "b@example.com", 2L, null, false);

        CountDownLatch course80InsideTx = new CountDownLatch(1);
        CountDownLatch releaseCourse80 = new CountDownLatch(1);

        EnrollmentService.TransactionRunner runner = new EnrollmentService.TransactionRunner() {
            @Override
            public <T> T executeInTransaction(EnrollmentService.TransactionCallback<T> callback) {
                return backend.executeInTransaction(tx -> {
                    T res = callback.apply(tx);
                    return res;
                });
            }
        };

        CourseLockRegistry lockRegistry = new CourseLockRegistry();
        EnrollmentService service = new EnrollmentService(
                lockRegistry, new EnrollmentQueueManager(), backend, runner, FIXED_CLOCK
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<?> f80 = pool.submit(() -> lockRegistry.runWithLock(80L, () -> {
            course80InsideTx.countDown();
            try {
                releaseCourse80.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));

        assertTrue(course80InsideTx.await(5, TimeUnit.SECONDS), "قفل الكورس 80 يجب أن يُحتجز");

        // الكورس 81 يجب أن ينتهي فوراً دون انتظار الكورس 80
        Future<EnrollmentService.EnrollmentOutcome> f81 = pool.submit(() -> service.enroll(s2, 81L));
        EnrollmentService.EnrollmentOutcome out81 = f81.get(2, TimeUnit.SECONDS);
        assertEquals(EnrollmentService.EnrollmentOutcomeType.ENROLLED, out81.outcomeType(),
                "توقف كورس 80 لا يجب أن يمنع كورس 81 من التقدم");

        releaseCourse80.countDown();
        f80.get(5, TimeUnit.SECONDS);
        pool.shutdown();
    }

    private static void testSessionExpirationEnforcement() {
        AtomicReference<Instant> current = new AtomicReference<>(Instant.parse("2026-12-22T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return current.get();
            }
        };

        SessionManager sm = new SessionManager(mutableClock, Duration.ofHours(1), Duration.ofMinutes(15));
        SessionContext ctx = sm.createSession(1L, "u@example.com", 1L, null, false);
        assertEquals(ctx.sessionId(), sm.requireSession(ctx.sessionId()).sessionId(), "الجلسة الجديدة صالحة");

        // تجاوز مهلة الخمول
        current.set(current.get().plus(Duration.ofMinutes(16)));
        boolean expired = false;
        try {
            sm.requireSession(ctx.sessionId());
        } catch (UnauthorizedActionException ex) {
            expired = true;
        }
        assertTrue(expired, "يجب رفض الجلسة بعد تجاوز مهلة الخمول");
    }

    private static void testRegistrationWindowCheckedAfterLock() throws Exception {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(new TechnicalWorkshop(
                90L, "Closing Soon", 1L, 5,
                NOW.minusHours(2), NOW.plusSeconds(30), NOW.plusDays(1), NOW.plusDays(2), false
        ));
        backend.addStudent(1L, "Late Student");

        AtomicReference<Instant> current = new AtomicReference<>(NOW.atZone(ZoneId.systemDefault()).toInstant());
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.systemDefault();
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return current.get();
            }
        };

        CourseLockRegistry lockRegistry = new CourseLockRegistry();
        EnrollmentService service = new EnrollmentService(
                lockRegistry, new EnrollmentQueueManager(), backend, backend, mutableClock
        );
        SessionContext session = new SessionManager().createSession(1L, "late@example.com", 1L, null, false);

        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<?> holder = pool.submit(() -> lockRegistry.runWithLock(90L, () -> {
            lockHeld.countDown();
            try {
                releaseLock.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));

        assertTrue(lockHeld.await(5, TimeUnit.SECONDS), "انتظار احتجاز القفل");
        Future<Boolean> lateAttempt = pool.submit(() -> {
            try {
                service.enroll(session, 90L);
                return false;
            } catch (RegistrationClosedException ex) {
                return true;
            }
        });

        // إغلاق وقت التسجيل أثناء انتظار الطلب الثاني للقفل
        Thread.sleep(50);
        current.set(NOW.plusMinutes(5).atZone(ZoneId.systemDefault()).toInstant());
        releaseLock.countDown();

        assertTrue(lateAttempt.get(5, TimeUnit.SECONDS), "يجب فحص الوقت بعد اكتساب القفل ورفض الطلب المغلق");
        holder.get(5, TimeUnit.SECONDS);
        pool.shutdown();
    }

    private static TrainingCourse openCourse(long id, int capacity) {
        return new TechnicalWorkshop(
                id, "Course " + id, 1L, capacity,
                NOW.minusDays(1), NOW.plusDays(2), NOW.plusDays(3), NOW.plusDays(5), false
        );
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + " | expected=" + expected + ", actual=" + actual);
        }
    }

    /**
     * مستودع بيانات داخل الذاكرة يدعم commit / rollback وصفة admins الديناميكية
     * بدون قفل synchronized عام على الخلفية كلها.
     */
    private static final class InMemoryBackend
            implements EnrollmentService.EnrollmentRepository,
                       EnrollmentService.TransactionRunner,
                       CourseService.CourseRepository {

        private final Map<Long, TrainingCourse> courses = new ConcurrentHashMap<>();
        private final Map<Long, String> students = new ConcurrentHashMap<>();
        private final Map<Long, Set<Long>> prerequisites = new ConcurrentHashMap<>();
        private final Set<Long> admins = ConcurrentHashMap.newKeySet();
        private final Object txGuard = new Object();
        private Map<String, Enrollment> enrollments = new HashMap<>();
        private Map<Long, EnrollmentService.WaitlistEntryRecord> waitlist = new HashMap<>();
        private final AtomicLong waitlistIdSeq = new AtomicLong(0);

        private static final EnrollmentService.TransactionContext DUMMY_TX = new EnrollmentService.TransactionContext() {
            @Override
            public <T> T unwrap(Class<T> type) {
                throw new UnsupportedOperationException("In-memory test transaction");
            }
        };

        void addCourse(TrainingCourse course) {
            courses.put(course.getId(), course);
        }

        void addStudent(long id, String name) {
            students.put(id, name);
        }

        void grantAdmin(long userId) {
            admins.add(userId);
        }

        void revokeAdmin(long userId) {
            admins.remove(userId);
        }

        void addPrerequisite(long courseId, long prereqCourseId) {
            prerequisites.computeIfAbsent(courseId, k -> new HashSet<>()).add(prereqCourseId);
        }

        void markCompleted(long courseId, long studentId) {
            synchronized (txGuard) {
                enrollments.put(key(courseId, studentId),
                        new Enrollment(courseId, studentId, Enrollment.Status.COMPLETED, NOW.minusDays(10), null));
            }
        }

        int countWaitlist(long courseId) {
            synchronized (txGuard) {
                return (int) waitlist.values().stream().filter(w -> w.courseId() == courseId).count();
            }
        }

        long findFirstWaitlistedStudentId(long courseId) {
            synchronized (txGuard) {
                return waitlist.values().stream()
                        .filter(w -> w.courseId() == courseId)
                        .min(Comparator.comparingLong(EnrollmentService.WaitlistEntryRecord::id))
                        .map(EnrollmentService.WaitlistEntryRecord::studentId)
                        .orElseThrow();
            }
        }

        @Override
        public <T> T executeInTransaction(EnrollmentService.TransactionCallback<T> callback) {
            synchronized (txGuard) {
                Map<String, Enrollment> enrollmentsBackup = new HashMap<>(enrollments);
                Map<Long, EnrollmentService.WaitlistEntryRecord> waitlistBackup = new HashMap<>(waitlist);
                try {
                    return callback.apply(DUMMY_TX);
                } catch (RuntimeException ex) {
                    enrollments = enrollmentsBackup;
                    waitlist = waitlistBackup;
                    throw ex;
                }
            }
        }

        @Override
        public Optional<TrainingCourse> findCourseForUpdate(EnrollmentService.TransactionContext tx, long courseId) {
            return Optional.ofNullable(courses.get(courseId));
        }

        @Override
        public Optional<String> findStudentFullName(EnrollmentService.TransactionContext tx, long studentId) {
            return Optional.ofNullable(students.get(studentId));
        }

        @Override
        public boolean isAdminForUpdate(EnrollmentService.TransactionContext tx, long actorUserId) {
            return admins.contains(actorUserId);
        }

        @Override
        public boolean isAdmin(long userId) {
            return admins.contains(userId);
        }

        @Override
        public Set<Long> findPrerequisiteCourseIds(EnrollmentService.TransactionContext tx, long courseId) {
            return prerequisites.getOrDefault(courseId, Set.of());
        }

        @Override
        public Set<Long> findCompletedCourseIds(EnrollmentService.TransactionContext tx, long studentId) {
            Set<Long> completed = new HashSet<>();
            for (Enrollment e : enrollments.values()) {
                if (e.getStudentId() == studentId && e.getStatus() == Enrollment.Status.COMPLETED) {
                    completed.add(e.getCourseId());
                }
            }
            return completed;
        }

        @Override
        public Optional<Enrollment> findEnrollmentForUpdate(
                EnrollmentService.TransactionContext tx, long courseId, long studentId) {
            return Optional.ofNullable(enrollments.get(key(courseId, studentId)));
        }

        @Override
        public int countEnrolledStudents(EnrollmentService.TransactionContext tx, long courseId) {
            int count = 0;
            for (Enrollment e : enrollments.values()) {
                if (e.getCourseId() == courseId && e.getStatus() == Enrollment.Status.ENROLLED) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public Enrollment insertEnrollment(
                EnrollmentService.TransactionContext tx, long courseId, long studentId, LocalDateTime enrolledAt) {
            Enrollment e = new Enrollment(courseId, studentId, Enrollment.Status.ENROLLED, enrolledAt, null);
            enrollments.put(key(courseId, studentId), e);
            return e;
        }

        @Override
        public Enrollment updateEnrollmentStatus(
                EnrollmentService.TransactionContext tx,
                long courseId,
                long studentId,
                Enrollment.Status newStatus,
                LocalDateTime timestamp) {
            Enrollment e = new Enrollment(courseId, studentId, newStatus, timestamp, null);
            enrollments.put(key(courseId, studentId), e);
            return e;
        }

        @Override
        public Optional<EnrollmentService.WaitlistEntryRecord> findWaitlistEntry(
                EnrollmentService.TransactionContext tx, long courseId, long studentId) {
            return waitlist.values().stream()
                    .filter(w -> w.courseId() == courseId && w.studentId() == studentId)
                    .findFirst();
        }

        @Override
        public EnrollmentService.WaitlistEntryRecord enqueueWaitlist(
                EnrollmentService.TransactionContext tx, long courseId, long studentId, LocalDateTime joinedAt) {
            long id = waitlistIdSeq.incrementAndGet();
            EnrollmentService.WaitlistEntryRecord record = new EnrollmentService.WaitlistEntryRecord(
                    id, courseId, studentId, students.getOrDefault(studentId, "Student " + studentId), joinedAt
            );
            waitlist.put(id, record);
            return record;
        }

        @Override
        public List<EnrollmentService.WaitlistEntryRecord> findWaitlistEntriesOrderedForUpdate(
                EnrollmentService.TransactionContext tx, long courseId) {
            return waitlist.values().stream()
                    .filter(w -> w.courseId() == courseId)
                    .sorted(Comparator.comparingLong(EnrollmentService.WaitlistEntryRecord::id))
                    .toList();
        }

        @Override
        public void deleteWaitlistEntry(EnrollmentService.TransactionContext tx, long waitlistEntryId) {
            waitlist.remove(waitlistEntryId);
        }

        @Override
        public void deleteWaitlistEntryByCourseAndStudent(
                EnrollmentService.TransactionContext tx, long courseId, long studentId) {
            waitlist.values().removeIf(w -> w.courseId() == courseId && w.studentId() == studentId);
        }

        @Override
        public List<CourseService.CourseSnapshot> findAllCourses() {
            synchronized (txGuard) {
                return courses.values().stream()
                        .map(c -> new CourseService.CourseSnapshot(c, "Instructor", countEnrolledStudents(DUMMY_TX, c.getId())))
                        .toList();
            }
        }

        @Override
        public Optional<CourseService.CourseSnapshot> findCourseById(long courseId) {
            synchronized (txGuard) {
                TrainingCourse c = courses.get(courseId);
                if (c == null) {
                    return Optional.empty();
                }
                return Optional.of(new CourseService.CourseSnapshot(
                        c, "Instructor", countEnrolledStudents(DUMMY_TX, courseId)
                ));
            }
        }

        @Override
        public Set<Long> findPrerequisiteCourseIds(long courseId) {
            return prerequisites.getOrDefault(courseId, Set.of());
        }

        @Override
        public List<CourseService.EnrollmentViewRecord> findEnrollmentsByCourse(long courseId) {
            synchronized (txGuard) {
                return enrollments.values().stream()
                        .filter(e -> e.getCourseId() == courseId)
                        .map(e -> new CourseService.EnrollmentViewRecord(
                                e, students.getOrDefault(e.getStudentId(), "Student " + e.getStudentId())
                        ))
                        .toList();
            }
        }

        private static String key(long courseId, long studentId) {
            return courseId + ":" + studentId;
        }
    }
}
