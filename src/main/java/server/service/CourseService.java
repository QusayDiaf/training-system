package server.service;

import server.entity.Enrollment;
import server.entity.TrainingCourse;
import server.exception.ResourceNotFoundException;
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

    private final CourseRepository courseRepository;
    private final Clock clock;

    public CourseService(CourseRepository courseRepository) {
        this(courseRepository, Clock.systemDefaultZone());
    }

    public CourseService(CourseRepository courseRepository, Clock clock) {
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
        if (session == null) {
            throw new UnauthorizedActionException("يجب تسجيل الدخول أولاً.");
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

    private CourseDTO toDTO(CourseSnapshot snapshot, LocalDateTime now) {
        return CourseMapper.toDTO(
                snapshot.course(),
                snapshot.instructorName(),
                snapshot.availableSeats(),
                now
        );
    }
}
