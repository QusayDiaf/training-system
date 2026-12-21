package server.service;

import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.entity.Enrollment;
import server.entity.TechnicalWorkshop;
import server.entity.TrainingCourse;
import server.exception.PrerequisiteMissingException;
import server.exception.TraineeAlreadyEnrolledException;
import server.exception.UnauthorizedActionException;
import server.security.SessionContext;
import server.security.SessionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * اختبار تزامن ومعاملات مستقل (Pure Java 21 بدون اعتماد على JUnit لأن pom.xml خالٍ من التبعيات حالياً).
 * يغطي:
 * 1) سباق المقعد الأخير (Last-Seat Race) بين 10 خيوط متزامنة.
 * 2) إدراج الخاسرين في قائمة الانتظار FIFO دون تكرار أو تجاوز للسعة.
 * 3) الإلغاء الذري + ترقية أقدم طالب في قائمة الانتظار (FIFO).
 * 4) إعادة التسجيل بعد CANCELLED ومنع التسجيل المكرر.
 * 5) رفض التسجيل عند نقص المتطلبات السابقة (COMPLETED).
 * 6) رفض تنفيذ عملية طالب بجلسة غير صالحة/بدور غير STUDENT.
 * 7) سلامة rollback وعدم تسريب بيانات لقائمة الانتظار بالذاكرة.
 */
public final class EnrollmentServiceConcurrencyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 18, 0);
    private static final Clock FIXED_CLOCK = Clock.fixed(
            NOW.atZone(ZoneId.systemDefault()).toInstant(),
            ZoneId.systemDefault()
    );

    public static void main(String[] args) throws Exception {
        testLastSeatRaceAndWaitlistAndPromotion();
        testPrerequisiteCheck();
        testReEnrollmentAfterCancelAndDuplicatePrevention();
        testSessionRoleEnforcement();
        testTransactionRollbackDoesNotLeakQueue();
        System.out.println("ALL_TESTS_PASSED (5/5)");
    }

    private static void testLastSeatRaceAndWaitlistAndPromotion() throws Exception {
        InMemoryBackend backend = new InMemoryBackend();
        long courseId = 100L;
        backend.addCourse(new TechnicalWorkshop(
                courseId,
                "Java 21 Concurrency Workshop",
                1L,
                1, // مقعد واحد فقط لاختبار السباق
                NOW.minusDays(1),
                NOW.plusDays(2),
                NOW.plusDays(3),
                NOW.plusDays(5),
                true
        ));

        SessionManager sessionManager = new SessionManager();
        int contenders = 10;
        List<SessionContext> sessions = new ArrayList<>();
        for (int i = 1; i <= contenders; i++) {
            long studentId = i;
            backend.addStudent(studentId, "Student " + studentId);
            sessions.add(sessionManager.createSession(
                    1000L + studentId,
                    "s" + studentId + "@example.com",
                    SessionContext.Role.STUDENT,
                    studentId,
                    null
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

        ready.await();
        start.countDown();

        int enrolledCount = 0;
        int waitlistedCount = 0;
        long enrolledStudentId = -1;
        Set<Integer> waitlistPositions = new HashSet<>();

        for (Future<EnrollmentService.EnrollmentOutcome> future : futures) {
            EnrollmentService.EnrollmentOutcome outcome = future.get();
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
        assertEquals(contenders - 1, queueManager.size(courseId), "حجم قائمة الانتظار بالذاكرة يجب أن يطابق قاعدة البيانات");

        long expectedFirstPromoted = backend.findFirstWaitlistedStudentId(courseId);
        SessionContext winnerSession = sessions.get((int) enrolledStudentId - 1);

        // الإلغاء الذري + ترقية أقدم طالب FIFO
        EnrollmentService.CancellationOutcome cancelOutcome = service.cancelEnrollment(winnerSession, courseId);
        assertTrue(cancelOutcome.cancelledEnrollment() != null, "يجب إرجاع سجل الإلغاء");
        assertEquals(Enrollment.Status.CANCELLED.name(), cancelOutcome.cancelledEnrollment().status(),
                "حالة التسجيل الملغى يجب أن تكون CANCELLED");
        assertTrue(cancelOutcome.promotedEnrollment() != null, "يجب ترقية أول طالب في قائمة الانتظار");
        assertEquals(expectedFirstPromoted, cancelOutcome.promotedEnrollment().studentId(),
                "الترقية يجب أن تحترم ترتيب FIFO");
        assertEquals(Enrollment.Status.ENROLLED.name(), cancelOutcome.promotedEnrollment().status(),
                "حالة الطالب المرقّى يجب أن تكون ENROLLED");
        assertEquals(contenders - 2, queueManager.size(courseId),
                "يجب أن ينقص حجم قائمة الانتظار بعد الترقية");
    }

    private static void testPrerequisiteCheck() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(10L, 5));
        backend.addCourse(openCourse(20L, 5));
        backend.addPrerequisite(20L, 10L);
        backend.addStudent(1L, "Sara Ali");

        SessionManager sessionManager = new SessionManager();
        SessionContext studentSession = sessionManager.createSession(
                50L, "sara@example.com", SessionContext.Role.STUDENT, 1L, null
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
                70L, "omar@example.com", SessionContext.Role.STUDENT, 7L, null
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

    private static void testSessionRoleEnforcement() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(40L, 2));

        SessionContext instructorSession = new SessionManager().createSession(
                99L, "inst@example.com", SessionContext.Role.INSTRUCTOR, null, 1L
        );

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), new EnrollmentQueueManager(), backend, backend, FIXED_CLOCK
        );

        boolean unauthorized = false;
        try {
            service.enroll(instructorSession, 40L);
        } catch (UnauthorizedActionException ex) {
            unauthorized = true;
        }
        assertTrue(unauthorized, "يجب منع غير الطلاب من التسجيل");
    }

    private static void testTransactionRollbackDoesNotLeakQueue() {
        InMemoryBackend backend = new InMemoryBackend();
        backend.addCourse(openCourse(50L, 1));
        backend.addStudent(1L, "First");
        backend.addStudent(2L, "Second");

        SessionManager sessionManager = new SessionManager();
        SessionContext s1 = sessionManager.createSession(1L, "1@ex.com", SessionContext.Role.STUDENT, 1L, null);
        SessionContext s2 = sessionManager.createSession(2L, "2@ex.com", SessionContext.Role.STUDENT, 2L, null);

        EnrollmentQueueManager queueManager = new EnrollmentQueueManager();
        AtomicInteger attempts = new AtomicInteger(0);

        EnrollmentService.TransactionRunner failingRunner = new EnrollmentService.TransactionRunner() {
            @Override
            public <T> T executeInTransaction(EnrollmentService.TransactionCallback<T> callback) {
                if (attempts.incrementAndGet() == 2) {
                    backend.executeInTransaction(callback);
                    throw new RuntimeException("Simulated commit failure");
                }
                return backend.executeInTransaction(callback);
            }
        };

        EnrollmentService service = new EnrollmentService(
                new CourseLockRegistry(), queueManager, backend, failingRunner, FIXED_CLOCK
        );

        service.enroll(s1, 50L);

        boolean failed = false;
        try {
            service.enroll(s2, 50L);
        } catch (RuntimeException ex) {
            failed = true;
        }
        assertTrue(failed, "يجب أن يظهر استثناء فشل المعاملة");
        assertEquals(0, queueManager.size(50L), "يجب ألا تتسرب تذكرة انتظار إلى الذاكرة عند فشل المعاملة");
    }

    private static TrainingCourse openCourse(long id, int capacity) {
        return new TechnicalWorkshop(
                id,
                "Course " + id,
                1L,
                capacity,
                NOW.minusDays(1),
                NOW.plusDays(2),
                NOW.plusDays(3),
                NOW.plusDays(5),
                false
        );
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(message + " | expected=" + expected + ", actual=" + actual);
        }
    }

    /**
     * مستودع بيانات داخل الذاكرة يدعم commit / rollback لمحاكاة معاملات JDBC.
     */
    private static final class InMemoryBackend
            implements EnrollmentService.EnrollmentRepository, EnrollmentService.TransactionRunner {

        private final Map<Long, TrainingCourse> courses = new HashMap<>();
        private final Map<Long, String> students = new HashMap<>();
        private final Map<Long, Set<Long>> prerequisites = new HashMap<>();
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

        void addPrerequisite(long courseId, long prereqCourseId) {
            prerequisites.computeIfAbsent(courseId, k -> new HashSet<>()).add(prereqCourseId);
        }

        void markCompleted(long courseId, long studentId) {
            enrollments.put(key(courseId, studentId),
                    new Enrollment(courseId, studentId, Enrollment.Status.COMPLETED, NOW.minusDays(10), null));
        }

        long findFirstWaitlistedStudentId(long courseId) {
            return waitlist.values().stream()
                    .filter(w -> w.courseId() == courseId)
                    .min(Comparator.comparing(EnrollmentService.WaitlistEntryRecord::joinedAt)
                            .thenComparingLong(EnrollmentService.WaitlistEntryRecord::id))
                    .map(EnrollmentService.WaitlistEntryRecord::studentId)
                    .orElseThrow();
        }

        @Override
        public synchronized <T> T executeInTransaction(EnrollmentService.TransactionCallback<T> callback) {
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

        @Override
        public Optional<TrainingCourse> findCourseForUpdate(EnrollmentService.TransactionContext tx, long courseId) {
            return Optional.ofNullable(courses.get(courseId));
        }

        @Override
        public Optional<String> findStudentFullName(EnrollmentService.TransactionContext tx, long studentId) {
            return Optional.ofNullable(students.get(studentId));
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
                    .sorted(Comparator.comparing(EnrollmentService.WaitlistEntryRecord::joinedAt)
                            .thenComparingLong(EnrollmentService.WaitlistEntryRecord::id))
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

        private static String key(long courseId, long studentId) {
            return courseId + ":" + studentId;
        }
    }
}
