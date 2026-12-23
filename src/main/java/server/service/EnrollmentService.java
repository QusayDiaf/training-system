package server.service;

import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.entity.Enrollment;
import server.entity.TrainingCourse;
import server.exception.CourseCapacityFullException;
import server.exception.PrerequisiteMissingException;
import server.exception.RegistrationClosedException;
import server.exception.ResourceNotFoundException;
import server.exception.TraineeAlreadyEnrolledException;
import server.exception.UnauthorizedActionException;
import server.mapper.EnrollmentMapper;
import server.security.SessionContext;
import shared.dto.EnrollmentDTO;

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
 * 2) ترتيب التزامن الصارم: قفل الكورس -> قراءة الوقت -> فتح معاملة (autoCommit=false)
 *    -> SELECT ... FOR UPDATE -> التحقق والحفظ -> commit -> تحديث الذاكرة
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

    private EnrollmentOutcome enrollInternal(SessionContext session, long courseId, boolean allowWaitlist) {
        long studentId = requireAuthenticatedStudentId(session);

        record CommitAction(EnrollmentOutcome outcome, Runnable syncStateAfterCommit) {}

        return lockRegistry.executeWithLock(courseId, () -> {
            // حساب الوقت بعد اكتساب القفل حتى لا يُقبل طلب انتظر حتى أُغلق التسجيل
            LocalDateTime now = LocalDateTime.now(clock);

            CommitAction result = transactionRunner.executeInTransaction(tx -> {
                TrainingCourse course = repository.findCourseForUpdate(tx, courseId)
                        .orElseThrow(() -> new ResourceNotFoundException("TrainingCourse", courseId));

                // 1) التحقق من نافذة التسجيل داخل القفل والمعاملة
                if (!course.isRegistrationOpen(now)) {
                    throw new RegistrationClosedException(courseId);
                }

                String studentName = repository.findStudentFullName(tx, studentId)
                        .orElseThrow(() -> new ResourceNotFoundException("Student", studentId));

                // 2) منع التكرار إذا كان ENROLLED أو COMPLETED (ويسمح بإعادة التسجيل بعد CANCELLED)
                Optional<Enrollment> existingOpt = repository.findEnrollmentForUpdate(tx, courseId, studentId);
                if (existingOpt.isPresent()) {
                    Enrollment.Status status = existingOpt.get().getStatus();
                    if (status == Enrollment.Status.ENROLLED || status == Enrollment.Status.COMPLETED) {
                        throw new TraineeAlreadyEnrolledException(courseId, studentId);
                    }
                }

                // 3) التحقق من إكمال جميع المتطلبات السابقة بحالة COMPLETED
                assertPrerequisitesCompleted(tx, courseId, studentId);

                // 4) التحقق من السعة داخل القفل والمعاملة + تجهيز التزامن مع الذاكرة
                int enrolledCount = repository.countEnrolledStudents(tx, courseId);
                if (enrolledCount > course.getCapacity()) {
                    throw new IllegalStateException(
                            "خلل في بيانات الكورس " + courseId + ": عدد المسجّلين يتجاوز السعة القصوى."
                    );
                }

                if (enrolledCount < course.getCapacity()) {
                    Enrollment enrollment = existingOpt.isPresent()
                            ? repository.updateEnrollmentStatus(
                                    tx, courseId, studentId, Enrollment.Status.ENROLLED, now)
                            : repository.insertEnrollment(tx, courseId, studentId, now);

                    repository.deleteWaitlistEntryByCourseAndStudent(tx, courseId, studentId);

                    int remainingSeats = course.getCapacity() - (enrolledCount + 1);
                    List<WaitlistEntryRecord> snapshotAfter =
                            queueManager.needsReload(courseId)
                                    ? repository.findWaitlistEntriesOrderedForUpdate(tx, courseId)
                                    : null;

                    EnrollmentDTO dto = EnrollmentMapper.toDTO(enrollment, course.getTitle(), studentName);
                    EnrollmentOutcome outcome = new EnrollmentOutcome(
                            EnrollmentOutcomeType.ENROLLED,
                            dto,
                            null
                    );
                    return new CommitAction(outcome, () -> {
                        if (snapshotAfter != null) {
                            queueManager.initializeCourseState(courseId, remainingSeats, toTickets(snapshotAfter));
                        } else {
                            queueManager.decrementAvailableSeats(courseId);
                            queueManager.remove(courseId, studentId);
                        }
                    });
                }

                // السعة ممتلئة
                if (!allowWaitlist) {
                    throw new CourseCapacityFullException(courseId);
                }

                Optional<WaitlistEntryRecord> existingWaitlist = repository.findWaitlistEntry(tx, courseId, studentId);
                WaitlistEntryRecord ticket = existingWaitlist.orElseGet(
                        () -> repository.enqueueWaitlist(tx, courseId, studentId, now)
                );

                List<WaitlistEntryRecord> ordered = repository.findWaitlistEntriesOrderedForUpdate(tx, courseId);
                int position = computeWaitlistPosition(ordered, studentId);
                boolean reload = queueManager.needsReload(courseId);

                EnrollmentOutcome outcome = new EnrollmentOutcome(
                        EnrollmentOutcomeType.WAITLISTED,
                        null,
                        position
                );
                return new CommitAction(outcome, () -> {
                    if (reload) {
                        queueManager.initializeCourseState(courseId, 0, toTickets(ordered));
                    } else {
                        queueManager.enqueueIfAbsent(courseId, ticket.id(), studentId, ticket.joinedAt());
                    }
                });
            });

            // تحديث الذاكرة يتم داخل قفل الكورس بعد نجاح commit المعاملة مباشرة
            syncAfterCommitSafely(courseId, result.syncStateAfterCommit());
            return result.outcome();
        });
    }

    /**
     * إلغاء تسجيل الطالب الحالي (من الجلسة فقط) وترقية أقدم طالب مؤهل في قائمة الانتظار ذرياً.
     */
    public CancellationOutcome cancelEnrollment(SessionContext session, long courseId) {
        long studentId = requireAuthenticatedStudentId(session);
        return cancelEnrollmentInternal(courseId, studentId, null);
    }

    /**
     * إلغاء تسجيل طالب محدد بواسطة مشرف موثّق.
     * يفصل هوية المنفّذ (session.userId()) عن الطالب المستهدف (targetStudentId)،
     * ويعيد التحقق من جدول admins داخل المعاملة قبل أي تعديل.
     */
    public CancellationOutcome cancelEnrollmentByAdmin(
            SessionContext session,
            long courseId,
            long targetStudentId
    ) {
        if (session == null) {
            throw new UnauthorizedActionException("يجب تسجيل الدخول أولاً.");
        }
        return cancelEnrollmentInternal(courseId, targetStudentId, session.userId());
    }

    private CancellationOutcome cancelEnrollmentInternal(long courseId, long targetStudentId, Long adminActorUserId) {
        record CommitAction(CancellationOutcome outcome, Runnable syncStateAfterCommit) {}

        return lockRegistry.executeWithLock(courseId, () -> {
            LocalDateTime now = LocalDateTime.now(clock);

            CommitAction result = transactionRunner.executeInTransaction(tx -> {
                TrainingCourse course = repository.findCourseForUpdate(tx, courseId)
                        .orElseThrow(() -> new ResourceNotFoundException("TrainingCourse", courseId));

                // إعادة التحقق الحي من صلاحية الإدارة داخل المعاملة قبل أي تعديل
                if (adminActorUserId != null && !repository.isAdminForUpdate(tx, adminActorUserId)) {
                    throw new UnauthorizedActionException("هذا الإجراء مخصص للمشرفين المعتمدين فقط.");
                }

                String studentName = repository.findStudentFullName(tx, targetStudentId)
                        .orElseThrow(() -> new ResourceNotFoundException("Student", targetStudentId));

                Optional<Enrollment> existingOpt = repository.findEnrollmentForUpdate(tx, courseId, targetStudentId);

                // حالة: الطالب موجود في قائمة الانتظار فقط وليس لديه تسجيل فعّال
                if (existingOpt.isEmpty() || existingOpt.get().getStatus() != Enrollment.Status.ENROLLED) {
                    Optional<WaitlistEntryRecord> waitlistEntry =
                            repository.findWaitlistEntry(tx, courseId, targetStudentId);
                    if (waitlistEntry.isPresent()) {
                        repository.deleteWaitlistEntry(tx, waitlistEntry.get().id());
                        boolean reload = queueManager.needsReload(courseId);
                        int availableNow = reload
                                ? Math.max(0, course.getCapacity() - repository.countEnrolledStudents(tx, courseId))
                                : 0;
                        List<WaitlistEntryRecord> remaining = reload
                                ? repository.findWaitlistEntriesOrderedForUpdate(tx, courseId)
                                : null;

                        CancellationOutcome outcome = new CancellationOutcome(null, true, null);
                        return new CommitAction(outcome, () -> {
                            if (reload) {
                                queueManager.initializeCourseState(courseId, availableNow, toTickets(remaining));
                            } else {
                                queueManager.remove(courseId, targetStudentId);
                            }
                        });
                    }
                    throw new ResourceNotFoundException(
                            "لا يوجد تسجيل فعّال (ENROLLED) أو طلب انتظار للطالب " + targetStudentId
                                    + " في الكورس " + courseId
                    );
                }

                // 1) إلغاء التسجيل الفعّال
                Enrollment cancelled = repository.updateEnrollmentStatus(
                        tx, courseId, targetStudentId, Enrollment.Status.CANCELLED, now
                );
                EnrollmentDTO cancelledDto = EnrollmentMapper.toDTO(cancelled, course.getTitle(), studentName);

                // 2) ترقية أقدم طالب مؤهل في قائمة الانتظار (ORDER BY id ASC) داخل نفس المعاملة
                List<Long> removedStudentIds = new ArrayList<>();
                EnrollmentDTO promotedDto = null;

                int enrolledCount = repository.countEnrolledStudents(tx, courseId);
                if (enrolledCount < course.getCapacity()) {
                    List<WaitlistEntryRecord> orderedWaitlist =
                            repository.findWaitlistEntriesOrderedForUpdate(tx, courseId);

                    for (WaitlistEntryRecord candidate : orderedWaitlist) {
                        long candidateId = candidate.studentId();

                        // إزالة المرشّح إذا كان مسجلاً فعلياً مسبقاً
                        Optional<Enrollment> candidateEnrollmentOpt =
                                repository.findEnrollmentForUpdate(tx, courseId, candidateId);
                        if (candidateEnrollmentOpt.isPresent()) {
                            Enrollment.Status st = candidateEnrollmentOpt.get().getStatus();
                            if (st == Enrollment.Status.ENROLLED || st == Enrollment.Status.COMPLETED) {
                                repository.deleteWaitlistEntry(tx, candidate.id());
                                removedStudentIds.add(candidateId);
                                continue;
                            }
                        }

                        // تخطي المرشّح إذا لم يعد مستوفياً للمتطلبات السابقة
                        if (!hasCompletedPrerequisites(tx, courseId, candidateId)) {
                            continue;
                        }

                        Enrollment promoted = candidateEnrollmentOpt.isPresent()
                                ? repository.updateEnrollmentStatus(
                                        tx, courseId, candidateId, Enrollment.Status.ENROLLED, now)
                                : repository.insertEnrollment(tx, courseId, candidateId, now);

                        repository.deleteWaitlistEntry(tx, candidate.id());
                        removedStudentIds.add(candidateId);
                        promotedDto = EnrollmentMapper.toDTO(
                                promoted, course.getTitle(), candidate.studentName()
                        );
                        break;
                    }
                }

                boolean reload = queueManager.needsReload(courseId);
                boolean promotedSomeone = promotedDto != null;
                int finalAvailableSeats = Math.max(0, course.getCapacity() - (enrolledCount + (promotedSomeone ? 1 : 0)));
                List<WaitlistEntryRecord> remainingWaitlist = reload
                        ? repository.findWaitlistEntriesOrderedForUpdate(tx, courseId)
                        : null;

                CancellationOutcome outcome = new CancellationOutcome(cancelledDto, false, promotedDto);
                return new CommitAction(outcome, () -> {
                    if (reload) {
                        queueManager.initializeCourseState(courseId, finalAvailableSeats, toTickets(remainingWaitlist));
                    } else {
                        for (Long removedId : removedStudentIds) {
                            queueManager.remove(courseId, removedId);
                        }
                        if (!promotedSomeone) {
                            queueManager.incrementAvailableSeats(courseId, course.getCapacity());
                        }
                    }
                });
            });

            // تحديث الذاكرة يتم داخل قفل الكورس بعد نجاح commit المعاملة مباشرة
            syncAfterCommitSafely(courseId, result.syncStateAfterCommit());
            return result.outcome();
        });
    }

    private void syncAfterCommitSafely(long courseId, Runnable syncAction) {
        try {
            syncAction.run();
        } catch (RuntimeException ex) {
            queueManager.markDirty(courseId);
            throw ex;
        }
    }

    private long requireAuthenticatedStudentId(SessionContext session) {
        if (session == null) {
            throw new UnauthorizedActionException("يجب تسجيل الدخول أولاً.");
        }
        if (!session.isStudent()) {
            throw new UnauthorizedActionException("هذه العملية متاحة للطلاب فقط.");
        }
        return session.requireStudentId();
    }

    private void assertPrerequisitesCompleted(TransactionContext tx, long courseId, long studentId) {
        Set<Long> required = repository.findPrerequisiteCourseIds(tx, courseId);
        if (required.isEmpty()) {
            return;
        }
        Set<Long> completed = repository.findCompletedCourseIds(tx, studentId);
        List<Long> missing = new ArrayList<>();
        for (Long prereqId : required) {
            if (!completed.contains(prereqId)) {
                missing.add(prereqId);
            }
        }
        if (!missing.isEmpty()) {
            throw new PrerequisiteMissingException(courseId, missing);
        }
    }

    private boolean hasCompletedPrerequisites(TransactionContext tx, long courseId, long studentId) {
        Set<Long> required = repository.findPrerequisiteCourseIds(tx, courseId);
        if (required.isEmpty()) {
            return true;
        }
        Set<Long> completed = repository.findCompletedCourseIds(tx, studentId);
        return completed.containsAll(required);
    }

    private int computeWaitlistPosition(List<WaitlistEntryRecord> ordered, long studentId) {
        int position = 1;
        for (WaitlistEntryRecord entry : ordered) {
            if (entry.studentId() == studentId) {
                return position;
            }
            position++;
        }
        return ordered.size();
    }

    private static List<EnrollmentQueueManager.WaitlistTicket> toTickets(List<WaitlistEntryRecord> records) {
        return records.stream()
                .map(r -> new EnrollmentQueueManager.WaitlistTicket(r.id(), r.courseId(), r.studentId(), r.joinedAt()))
                .toList();
    }
}
