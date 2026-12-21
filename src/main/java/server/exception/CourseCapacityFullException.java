package server.exception;

/**
 * يُرمى عند امتلاء السعة القصوى للكورس وعدم توفر مقاعد متاحة.
 */
public class CourseCapacityFullException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "COURSE_CAPACITY_FULL";

    public CourseCapacityFullException(String message) {
        super(message);
    }

    public CourseCapacityFullException(String message, Throwable cause) {
        super(message, cause);
    }

    public CourseCapacityFullException(long courseId) {
        super("اكتملت السعة القصوى للكورس رقم: " + courseId);
    }
}
