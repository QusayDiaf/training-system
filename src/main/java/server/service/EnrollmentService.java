package server.service;

import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.entity.Enrollment;
import server.entity.TrainingCourse;
import server.exception.CourseCapacityFullException;
import server.exception.DataAccessException;
import server.exception.PrerequisiteMissingException;
import server.exception.RegistrationClosedException;
import server.exception.ResourceNotFoundException;
import server.exception.TraineeAlreadyEnrolledException;
import server.exception.UnauthorizedActionException;
import server.mapper.EnrollmentMapper;
import server.security.SessionContext;
import shared.dto.EnrollmentDTO;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * خدمة التسجيل والإلغاء وإدارة قائمة الانتظار (FIFO).
 *
 * الضمانات المعمارية المطبّقة:
 * 1) هوية الطالب تُؤخذ حصرياً من SessionContext الموثّق (لا ثقة بأي studentId يرسله الكلاينت).
 * 2) ترتيب التزامن الصارم: قفل الكورس -> فتح معاملة (autoCommit=false)
 *    -> SELECT ... FOR UPDATE -> قراءة الوقت -> التحقق والحفظ -> commit -> تحديث الذاكرة
 *    (AtomicInteger + ConcurrentLinkedQueue) -> تحرير القفل.
 * 3) الإلغاء + ترقية أقدم طالب مؤهل في قائمة الانتظار (ORDER BY id ASC) يتمان ذرياً في نفس المعاملة.
 * 4) العمليات الإدارية (cancelEnrollmentByAdmin) تعيد التحقق من جدول admins داخل المعاملة
 *    عبر {@link EnrollmentRepository#isAdminForUpdate(TransactionContext, long)} قبل أي تعديل.
 */
public class EnrollmentService {

    public enum EnrollmentOutcomeType {
        ENROLLED,
        WAITLISTED
    }

    /**
     * نتيجة طلب التسجيل: إما تسجيل فوري أو إدراج في قائمة الانتظار مع الترتيب.
     */
    public record EnrollmentOutcome(
            EnrollmentOutcomeType outcomeType,
            EnrollmentDTO enrollment,
            Integer waitlistPosition
    ) {}

    /**
     * نتيجة الإلغاء مع بيانات الطالب الذي تمت ترقيته تلقائياً من قائمة الانتظار (إن وُجد).
     */
    public record CancellationOutcome(
            EnrollmentDTO cancelledEnrollment,
            boolean removedFromWaitlist,
            EnrollmentDTO promotedEnrollment
    ) {}

    /**
     * مدخل قائمة الانتظار القادم من طبقة الـ DAO (waitlist_entries).
     * يجب أن يكون مرتباً: ORDER BY id ASC.
     */
    public record WaitlistEntryRecord(
            long id,
            long courseId,
            long studentId,
            String studentName,
            LocalDateTime joinedAt
    ) {}

    /**
     * سياق معاملة قاعدة البيانات الممرّر من TransactionRunner.
     * في تنفيذ JDBC يغلف هذا الكائن Connection مع autoCommit(false).
     */
    public interface TransactionContext {
        <T> T unwrap(Class<T> type);
    }

    /**
     * مشغّل المعاملات: في طبقة JDBC يقوم بفتح Connection، ضبط setAutoCommit(false)،
     * تنفيذ callback، ثم commit عند النجاح أو rollback عند أي استثناء.
     */
    @FunctionalInterface
    public interface TransactionRunner {
        <T> T executeInTransaction(TransactionCallback<T> callback);
    }

    @FunctionalInterface
    public interface TransactionCallback<T> {
        T apply(TransactionContext tx);
    }

    /**
     * عقد الربط مع طبقة الـ DAO (جميع الدوال تُنفّذ ضمن TransactionContext / Connection واحدة).
     * ملاحظة: عند الربط مع MySQL تُنفّذ دوال القراءة الحساسة باستخدام SELECT ... FOR UPDATE / FOR SHARE.
     */
    public interface EnrollmentRepository {
        Optional<TrainingCourse> findCourseForUpdate(TransactionContext tx, long courseId);

        Optional<String> findStudentFullName(TransactionContext tx, long studentId);

        /**
         * يعيد التحقق الحي من وجود صف للمنفّذ في جدول admins داخل نفس المعاملة:
         * SELECT user_id FROM admins WHERE user_id = ? FOR SHARE
         */
        boolean isAdminForUpdate(TransactionContext tx, long actorUserId);

        Set<Long> findPrerequisiteCourseIds(TransactionContext tx, long courseId);

        Set<Long> findCompletedCourseIds(TransactionContext tx, long studentId);

        Optional<Enrollment> findEnrollmentForUpdate(TransactionContext tx, long courseId, long studentId);

        int countEnrolledStudents(TransactionContext tx, long courseId);

        Enrollment insertEnrollment(TransactionContext tx, long courseId, long studentId, LocalDateTime enrolledAt);

        Enrollment updateEnrollmentStatus(
                TransactionContext tx,
                long courseId,
                long studentId,
                Enrollment.Status newStatus,
                LocalDateTime timestamp
        );

        Optional<WaitlistEntryRecord> findWaitlistEntry(TransactionContext tx, long courseId, long studentId);

        WaitlistEntryRecord enqueueWaitlist(TransactionContext tx, long courseId, long studentId, LocalDateTime joinedAt);

        List<WaitlistEntryRecord> findWaitlistEntriesOrderedForUpdate(TransactionContext tx, long courseId);

        void deleteWaitlistEntry(TransactionContext tx, long waitlistEntryId);

        void deleteWaitlistEntryByCourseAndStudent(TransactionContext tx, long courseId, long studentId);
    }

    private final CourseLockRegistry lockRegistry;
    private final EnrollmentQueueManager queueManager;
    private final EnrollmentRepository repository;
    private final TransactionRunner transactionRunner;
    private final Clock clock;

    public EnrollmentService(
            CourseLockRegistry lockRegistry,
            EnrollmentQueueManager queueManager,
            EnrollmentRepository repository,
            TransactionRunner transactionRunner
    ) {
        this(lockRegistry, queueManager, repository, transactionRunner, Clock.systemDefaultZone());
    }

    public EnrollmentService(
            CourseLockRegistry lockRegistry,
            EnrollmentQueueManager queueManager,
            EnrollmentRepository repository,
            TransactionRunner transactionRunner,
            Clock clock
    ) {
        this.lockRegistry = Objects.requireNonNull(lockRegistry, "lockRegistry مطلوب.");
        this.queueManager = Objects.requireNonNull(queueManager, "queueManager مطلوب.");
        this.repository = Objects.requireNonNull(repository, "repository مطلوب.");
        this.transactionRunner = Objects.requireNonNull(transactionRunner, "transactionRunner مطلوب.");
        this.clock = Objects.requireNonNull(clock, "clock مطلوب.");
    }

    /**
     * تسجيل الطالب الحالي (من الجلسة فقط) في الكورس.
     * عند امتلاء السعة يُضاف تلقائياً إلى قائمة الانتظار FIFO.
     */
    public EnrollmentOutcome enroll(SessionContext session, long courseId) {
        return enrollInternal(session, courseId, true);
    }

    /**
     * تسجيل الطالب الحالي (من الجلسة فقط) في الكورس مع رمي CourseCapacityFullException
     * بدلاً من الإدراج في قائمة الانتظار عند امتلاء المقاعد.
     */
    public EnrollmentOutcome enrollOrThrowWhenFull(SessionContext session, long courseId) {
        return enrollInternal(session, courseId, false);
    }

    public interface AcademicRepository extends EnrollmentRepository {
        boolean isInstructor(TransactionContext tx, long instructorId, long userId);
        boolean isStudent(TransactionContext tx, long studentId, long userId);
        Enrollment saveScore(TransactionContext tx, long courseId, long studentId, BigDecimal score);
    }

    private record Committed<T>(T value, int available, List<EnrollmentQueueManager.WaitlistTicket> tickets) {}

    // جميع المسارات تستخدم نفس القفل ونفس الاتصال وتنشر لقطة واحدة بعد نجاح الحفظ.
    <T> T runLocked(SessionContext actor, long courseId, TransactionCallback<T> operation) {
        return lockRegistry.executeWithLock(courseId, () -> {
            Committed<T> result;
            try {
                result = transactionRunner.executeInTransaction(tx -> {
                    T value = operation.apply(tx);
                    TrainingCourse current = courseForUpdate(tx, courseId);
                    int available = current.getCapacity() - repository.countEnrolledStudents(tx, courseId);
                    if (available < 0) throw new IllegalStateException("تجاوز عدد المسجلين السعة.");
                    var tickets = repository.findWaitlistEntriesOrderedForUpdate(tx, courseId).stream()
                            .map(r -> new EnrollmentQueueManager.WaitlistTicket(
                                    r.id(), r.courseId(), r.studentId(), r.joinedAt())).toList();
                    if (actor != null) SessionContext.requireActive(actor);
                    return new Committed<>(value, available, tickets);
                });
            } catch (DataAccessException e) {
                // قد ينقطع الاتصال أثناء commit. في هذه الحالة لا نعتمد على الذاكرة.
                if (e.wasCommitAttempted()) queueManager.markDirty(courseId);
                throw e;
            }
            try {
                queueManager.initializeCourseState(courseId, result.available(), result.tickets());
            } catch (RuntimeException e) {
                queueManager.markDirty(courseId);
                System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING,
                        "تعذر تحديث الذاكرة بعد الحفظ للكورس " + courseId);
            }
            return result.value();
        });
    }

    public void restoreCourseState(long courseId) {
        runLocked(null, courseId, tx -> null);
    }

    private TrainingCourse courseForUpdate(TransactionContext tx, long id) {
        return repository.findCourseForUpdate(tx, id)
                .orElseThrow(() -> new ResourceNotFoundException("TrainingCourse", id));
    }

    private void checkStudent(TransactionContext tx, SessionContext session) {
        SessionContext.requireActive(session);
        long studentId = session.requireStudentId();
        if (repository instanceof AcademicRepository db && !db.isStudent(tx, studentId, session.userId())) {
            throw new UnauthorizedActionException("ملف الطالب غير مرتبط بالحساب.");
        }
    }

    private String studentName(TransactionContext tx, long studentId) {
        return repository.findStudentFullName(tx, studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student", studentId));
    }

    private LocalDateTime registrationTime(TrainingCourse course) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (!course.isRegistrationOpen(now)) throw new RegistrationClosedException(course.getId());
        return now;
    }

    private EnrollmentOutcome enrollInternal(SessionContext session, long courseId, boolean allowWaitlist) {
        SessionContext.requireActive(session);
        long studentId = session.requireStudentId();
        return runLocked(session, courseId, tx -> {
            TrainingCourse course = courseForUpdate(tx, courseId);
            checkStudent(tx, session);
            registrationTime(course);
            String name = studentName(tx, studentId);
            var existing = repository.findEnrollmentForUpdate(tx, courseId, studentId);
            if (existing.isPresent() && existing.get().getStatus() != Enrollment.Status.CANCELLED) {
                throw new TraineeAlreadyEnrolledException(courseId, studentId);
            }
            Set<Long> required = repository.findPrerequisiteCourseIds(tx, courseId);
            List<Long> missing = missingPrerequisites(tx, required, studentId);
            if (!missing.isEmpty()) throw new PrerequisiteMissingException(courseId, missing);

            // لا يتجاوز طلب جديد منتظراً مؤهلاً حتى إذا تغيرت السعة من خارج العملية.
            var promoted = fillSeats(tx, course, true);
            for (EnrollmentDTO dto : promoted) {
                if (dto.studentId() == studentId) {
                    return new EnrollmentOutcome(EnrollmentOutcomeType.ENROLLED, dto, null);
                }
            }
            int count = repository.countEnrolledStudents(tx, courseId);
            var waiting = repository.findWaitlistEntry(tx, courseId, studentId);
            SessionContext.requireActive(session);
            LocalDateTime now = registrationTime(course);
            if (count < course.getCapacity()) {
                Enrollment row = activate(tx, courseId, studentId, existing, now);
                repository.deleteWaitlistEntryByCourseAndStudent(tx, courseId, studentId);
                return new EnrollmentOutcome(EnrollmentOutcomeType.ENROLLED,
                        EnrollmentMapper.toDTO(row, course.getTitle(), name), null);
            }
            if (!allowWaitlist) throw new CourseCapacityFullException(courseId);
            if (waiting.isEmpty()) repository.enqueueWaitlist(tx, courseId, studentId, now);
            int position = position(tx, courseId, studentId).orElseThrow();
            return new EnrollmentOutcome(EnrollmentOutcomeType.WAITLISTED, null, position);
        });
    }

    public Optional<Integer> getWaitlistPosition(SessionContext session, long courseId) {
        SessionContext.requireActive(session);
        return runLocked(session, courseId, tx -> {
            courseForUpdate(tx, courseId);
            checkStudent(tx, session);
            return position(tx, courseId, session.requireStudentId());
        });
    }

    private Optional<Integer> position(TransactionContext tx, long courseId, long studentId) {
        int position = 1;
        for (var row : repository.findWaitlistEntriesOrderedForUpdate(tx, courseId)) {
            if (row.studentId() == studentId) return Optional.of(position);
            position++;
        }
        return Optional.empty();
    }

    public CancellationOutcome cancelEnrollment(SessionContext session, long courseId) {
        SessionContext.requireActive(session);
        return cancelEnrollmentInternal(session, courseId, session.requireStudentId(), false);
    }

    public CancellationOutcome cancelEnrollmentByAdmin(SessionContext session, long courseId, long targetStudentId) {
        SessionContext.requireActive(session);
        return cancelEnrollmentInternal(session, courseId, targetStudentId, true);
    }

    private CancellationOutcome cancelEnrollmentInternal(SessionContext session, long courseId,
                                                          long studentId, boolean admin) {
        return runLocked(session, courseId, tx -> {
            TrainingCourse course = courseForUpdate(tx, courseId);
            if (admin) {
                if (!repository.isAdminForUpdate(tx, session.userId())) {
                    throw new UnauthorizedActionException("هذا الإجراء مخصص للمشرفين المعتمدين فقط.");
                }
            } else {
                checkStudent(tx, session);
            }
            String name = studentName(tx, studentId);
            var row = repository.findEnrollmentForUpdate(tx, courseId, studentId);
            var ticket = repository.findWaitlistEntry(tx, courseId, studentId);
            SessionContext.requireActive(session);
            if (ticket.isPresent()) repository.deleteWaitlistEntry(tx, ticket.get().id());
            if (row.isEmpty() || row.get().getStatus() != Enrollment.Status.ENROLLED) {
                if (ticket.isPresent()) return new CancellationOutcome(null, true, null);
                throw new ResourceNotFoundException("Active enrollment", studentId);
            }
            var cancelled = repository.updateEnrollmentStatus(tx, courseId, studentId,
                    Enrollment.Status.CANCELLED, LocalDateTime.now(clock));
            // نحافظ على سياسة الإلغاء والترقية القائمة، وتشمل طلبات الانتظار السابقة للإغلاق.
            var promoted = fillSeats(tx, course, false);
            return new CancellationOutcome(EnrollmentMapper.toDTO(cancelled, course.getTitle(), name),
                    false, promoted.isEmpty() ? null : promoted.getFirst());
        });
    }

    private Enrollment activate(TransactionContext tx, long id, long student, Optional<Enrollment> old,
                                LocalDateTime now) {
        return old.isPresent()
                ? repository.updateEnrollmentStatus(tx, id, student, Enrollment.Status.ENROLLED, now)
                : repository.insertEnrollment(tx, id, student, now);
    }

    List<EnrollmentDTO> fillSeats(TransactionContext tx, TrainingCourse course, boolean requireOpen) {
        long id = course.getId();
        int free = course.getCapacity() - repository.countEnrolledStudents(tx, id);
        if (free <= 0) return List.of();
        List<EnrollmentDTO> promoted = new ArrayList<>();
        var tickets = repository.findWaitlistEntriesOrderedForUpdate(tx, id);
        if (tickets.isEmpty()) return List.of();
        Set<Long> required = repository.findPrerequisiteCourseIds(tx, id);
        for (var ticket : tickets) {
            long student = ticket.studentId();
            var old = repository.findEnrollmentForUpdate(tx, id, student);
            if (old.isPresent() && old.get().getStatus() != Enrollment.Status.CANCELLED) {
                repository.deleteWaitlistEntry(tx, ticket.id());
                continue;
            }
            if (!missingPrerequisites(tx, required, student).isEmpty()) continue;
            LocalDateTime now = requireOpen ? registrationTime(course) : LocalDateTime.now(clock);
            var row = activate(tx, id, student, old, now);
            repository.deleteWaitlistEntry(tx, ticket.id());
            promoted.add(EnrollmentMapper.toDTO(row, course.getTitle(), ticket.studentName()));
            if (--free == 0) break;
        }
        return promoted;
    }

    private List<Long> missingPrerequisites(TransactionContext tx, Set<Long> required, long student) {
        if (required.isEmpty()) return List.of();
        var completed = repository.findCompletedCourseIds(tx, student);
        return required.stream().filter(p -> !completed.contains(p)).sorted().toList();
    }

    public EnrollmentDTO setGrade(SessionContext session, long courseId, long studentId, BigDecimal score) {
        Enrollment.validateScore(Objects.requireNonNull(score, "الدرجة مطلوبة."));
        return assess(session, courseId, studentId, score);
    }

    public EnrollmentDTO completeCourse(SessionContext session, long courseId, long studentId) {
        return assess(session, courseId, studentId, null);
    }

    private EnrollmentDTO assess(SessionContext session, long id, long studentId, BigDecimal score) {
        SessionContext.requireActive(session);
        return runLocked(session, id, tx -> {
            TrainingCourse course = courseForUpdate(tx, id);
            if (!(repository instanceof AcademicRepository db)
                    || session.requireInstructorId() != course.getInstructorId()
                    || !db.isInstructor(tx, course.getInstructorId(), session.userId())
                    || db.isStudent(tx, studentId, session.userId())) {
                throw new UnauthorizedActionException("التقييم لمدرب الكورس فقط ولا يجوز تقييم النفس.");
            }
            var old = repository.findEnrollmentForUpdate(tx, id, studentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Enrollment", studentId));
            if (old.getStatus() == Enrollment.Status.CANCELLED ||
                    (score == null && old.getStatus() == Enrollment.Status.COMPLETED)) {
                throw new IllegalStateException("حالة التسجيل لا تسمح بهذه العملية.");
            }
            SessionContext.requireActive(session);
            Enrollment result;
            if (score != null) {
                result = db.saveScore(tx, id, studentId, score);
            } else {
                result = repository.updateEnrollmentStatus(tx, id, studentId, Enrollment.Status.COMPLETED,
                        LocalDateTime.now(clock));
                if (course.isRegistrationOpen(LocalDateTime.now(clock))) fillSeats(tx, course, true);
            }
            return EnrollmentMapper.toDTO(result, course.getTitle(), studentName(tx, studentId));
        });
    }
}
