package server.service;

import server.entity.Enrollment;
import server.entity.TrainingCourse;
import server.exception.ResourceNotFoundException;
import server.exception.InvalidCourseException;
import server.service.EnrollmentService.TransactionContext;
import server.service.EnrollmentService.TransactionRunner;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import server.exception.UnauthorizedActionException;
import server.mapper.CourseMapper;
import server.mapper.EnrollmentMapper;
import server.security.SessionContext;
import shared.dto.CourseDTO;
import shared.dto.EnrollmentDTO;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * خدمة استعراض الكورسات والتحقق من المتطلبات وقوائم المسجلين.
 * تعتمد على TrainingCourse / courseId (المطابق لـ training_courses.id).
 */
public class CourseService {

    /**
     * بيانات الكورس مع عدد المقاعد المشغولة واسم المدرّب كما ترجعها طبقة الـ DAO.
     */
    public record CourseSnapshot(
            TrainingCourse course,
            String instructorName,
            int activeEnrollmentCount
    ) {
        public CourseSnapshot {
            Objects.requireNonNull(course, "course مطلوب.");
            Objects.requireNonNull(instructorName, "instructorName مطلوب.");
        }

        public int availableSeats() {
            return Math.max(0, course.getCapacity() - activeEnrollmentCount);
        }
    }

    /**
     * سجل عرض قيد التسجيل مع اسم الطالب.
     */
    public record EnrollmentViewRecord(
            Enrollment enrollment,
            String studentName
    ) {
        public EnrollmentViewRecord {
            Objects.requireNonNull(enrollment, "enrollment مطلوب.");
            Objects.requireNonNull(studentName, "studentName مطلوب.");
        }
    }

    /**
     * عقد الربط مع طبقة الـ DAO (CourseDAO / EnrollmentDAO / UserDAO).
     */
    public interface CourseRepository {
        List<CourseSnapshot> findAllCourses();

        Optional<CourseSnapshot> findCourseById(long courseId);

        Set<Long> findPrerequisiteCourseIds(long courseId);

        List<EnrollmentViewRecord> findEnrollmentsByCourse(long courseId);

        /**
         * يتحقق من الصلاحية الحالية للمشرف من جدول admins مباشرة (لا يعتمد على session.isAdmin).
         */
        boolean isAdmin(long userId);
    }

    public enum Editor { ADMIN, OWNER }

    public interface ManagementRepository extends CourseRepository {
        TransactionRunner transactions();
        Map<Long, TrainingCourse> lockCatalog(TransactionContext tx);
        Map<Long, Set<Long>> prerequisites(TransactionContext tx);
        boolean isAdmin(TransactionContext tx, long userId);
        boolean ownsInstructor(TransactionContext tx, long userId, long instructorId);
        int activeCount(TransactionContext tx, long courseId);
        long save(TransactionContext tx, TrainingCourse course, Set<Long> required);
        List<EnrollmentViewRecord> roster(TransactionContext tx, long courseId);
        TrainingCourse lockCourseForRead(TransactionContext tx, long courseId);
    }

    private final EnrollmentService enrollmentService;
    private final Set<Editor> editors;
    private final CourseRepository courseRepository;
    private final Clock clock;

    public CourseService(CourseRepository courseRepository) {
        this(courseRepository, Clock.systemDefaultZone());
    }

    public CourseService(CourseRepository courseRepository, Clock clock) {
        this(courseRepository, clock, null, Set.of());
    }

    public CourseService(CourseRepository courseRepository, Clock clock,
                         EnrollmentService enrollmentService, Set<Editor> editors) {
        this.editors = Set.copyOf(editors);
        this.enrollmentService = enrollmentService;
        if (!editors.isEmpty() && (enrollmentService == null || !(courseRepository instanceof ManagementRepository))) {
            throw new IllegalArgumentException("Course management needs transactional repositories");
        }
        this.courseRepository = Objects.requireNonNull(courseRepository, "courseRepository مطلوب.");
        this.clock = Objects.requireNonNull(clock, "clock مطلوب.");
    }

    /**
     * يرجع جميع الكورسات كقائمة CourseDTO مع حساب المقاعد المتاحة وحالة نافذة التسجيل.
     */
    public List<CourseDTO> listCourses() {
        LocalDateTime now = LocalDateTime.now(clock);
        return courseRepository.findAllCourses().stream()
                .map(snapshot -> toDTO(snapshot, now))
                .toList();
    }

    /**
     * يرجع الكورسات المفتوحة للتسجيل حالياً فقط.
     */
    public List<CourseDTO> listOpenCourses() {
        LocalDateTime now = LocalDateTime.now(clock);
        return courseRepository.findAllCourses().stream()
                .filter(snapshot -> snapshot.course().isRegistrationOpen(now))
                .map(snapshot -> toDTO(snapshot, now))
                .toList();
    }

    /**
     * يرجع تفاصيل كورس محدد أو يرمي ResourceNotFoundException.
     */
    public CourseDTO getCourseById(long courseId) {
        LocalDateTime now = LocalDateTime.now(clock);
        CourseSnapshot snapshot = courseRepository.findCourseById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("TrainingCourse", courseId));
        return toDTO(snapshot, now);
    }

    /**
     * يرجع معرّفات الكورسات التي يجب إكمالها (COMPLETED) قبل التسجيل في هذا الكورس.
     */
    public Set<Long> getPrerequisiteCourseIds(long courseId) {
        if (courseRepository.findCourseById(courseId).isEmpty()) {
            throw new ResourceNotFoundException("TrainingCourse", courseId);
        }
        return courseRepository.findPrerequisiteCourseIds(courseId);
    }

    /**
     * يرجع قائمة المسجّلين في كورس معيّن.
     * مسموح للأستاذ المالك للكورس (instructorId) أو لمشرف حالٍ موثّق من جدول admins.
     */
    public List<EnrollmentDTO> listCourseRoster(SessionContext session, long courseId) {
        SessionContext.requireActive(session);
        if (courseRepository instanceof ManagementRepository db) {
            return db.transactions().executeInTransaction(tx -> {
                TrainingCourse course = db.lockCourseForRead(tx, courseId);
                if (!isOwner(db, tx, session, course.getInstructorId()) && !db.isAdmin(tx, session.userId())) {
                    throw new UnauthorizedActionException("غير مصرح لك باستعراض الكشف.");
                }
                var rows = db.roster(tx, courseId);
                SessionContext.requireActive(session);
                return rows.stream().map(row -> EnrollmentMapper.toDTO(
                        row.enrollment(), course.getTitle(), row.studentName())).toList();
            });
        }

        CourseSnapshot snapshot = courseRepository.findCourseById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("TrainingCourse", courseId));

        boolean isCourseOwner = session.isInstructor()
                && session.instructorId() != null
                && session.instructorId() == snapshot.course().getInstructorId();

        // لغير المالك يُعاد التحقق الحي من جدول admins بدلاً من الاعتماد على قيمة الجلسة المخزنة
        if (!isCourseOwner && !courseRepository.isAdmin(session.userId())) {
            throw new UnauthorizedActionException("غير مصرح لك باستعراض قائمة المسجّلين لهذا الكورس.");
        }

        String courseTitle = snapshot.course().getTitle();
        return courseRepository.findEnrollmentsByCourse(courseId).stream()
                .map(record -> EnrollmentMapper.toDTO(
                        record.enrollment(),
                        courseTitle,
                        record.studentName()
                ))
                .toList();
    }

    public long createCourse(SessionContext session, TrainingCourse draft, Set<Long> required) {
        if (draft.getId() != 0) throw new InvalidCourseException("رقم الكورس الجديد تولده قاعدة البيانات.");
        ManagementRepository db = editorRepository(session);
        Set<Long> ids = Set.copyOf(required);
        return db.transactions().executeInTransaction(tx -> save(db, tx, session, draft, ids));
    }

    public void updateCourse(SessionContext session, TrainingCourse course, Set<Long> required) {
        ManagementRepository db = editorRepository(session);
        Set<Long> ids = Set.copyOf(required);
        enrollmentService.runLocked(session, course.getId(), tx -> {
            save(db, tx, session, course, ids);
            if (course.isRegistrationOpen(LocalDateTime.now(clock))) {
                enrollmentService.fillSeats(tx, course, true);
            }
            return null;
        });
    }

    private ManagementRepository editorRepository(SessionContext session) {
        SessionContext.requireActive(session);
        if (editors.isEmpty()) throw new UnauthorizedActionException("لم تُفعّل صلاحيات إدارة الكورسات.");
        return (ManagementRepository) courseRepository;
    }

    private boolean isOwner(ManagementRepository db, TransactionContext tx, SessionContext session, long instructor) {
        return session.isInstructor() && session.requireInstructorId() == instructor
                && db.ownsInstructor(tx, session.userId(), instructor);
    }

    private long save(ManagementRepository db, TransactionContext tx, SessionContext session,
                      TrainingCourse course, Set<Long> required) {
        // ترتيب واحد عند تحرير المتطلبات، فلا تنجح إضافتان متعاكستان معاً.
        var catalog = db.lockCatalog(tx);
        long id = course.getId();
        TrainingCourse old = catalog.get(id);
        if (id != 0 && old == null) throw new ResourceNotFoundException("Course", id);
        boolean owner = editors.contains(Editor.OWNER)
                && (old == null || old.getInstructorId() == course.getInstructorId())
                && isOwner(db, tx, session, course.getInstructorId());
        if (!owner && !(editors.contains(Editor.ADMIN) && db.isAdmin(tx, session.userId()))) {
            throw new UnauthorizedActionException("صلاحية تعديل الكورس غير متاحة.");
        }
        SessionContext.requireActive(session);
        if (old != null && course.getCapacity() < db.activeCount(tx, id)) {
            throw new InvalidCourseException("السعة أقل من عدد الطلبة المسجلين.");
        }
        if (course.getRegistrationStart().getNano() != 0 || course.getRegistrationEnd().getNano() != 0
                || course.getStartDate().getNano() != 0 || course.getEndDate().getNano() != 0) {
            throw new InvalidCourseException("دقة مواعيد الكورس في MySQL هي الثانية.");
        }
        var graph = db.prerequisites(tx);
        var pending = new ArrayDeque<>(required);
        var seen = new HashSet<Long>();
        while (!pending.isEmpty()) {
            long next = pending.removeFirst();
            if (next == id) throw new InvalidCourseException("متطلبات دائرية.");
            if (!catalog.containsKey(next)) throw new ResourceNotFoundException("Prerequisite", next);
            if (seen.add(next)) pending.addAll(graph.getOrDefault(next, Set.of()));
        }
        return db.save(tx, course, required);
    }

    private CourseDTO toDTO(CourseSnapshot snapshot, LocalDateTime now) {
        return CourseMapper.toDTO(
                snapshot.course(),
                snapshot.instructorName(),
                snapshot.availableSeats(),
                now
        );
    }
}
