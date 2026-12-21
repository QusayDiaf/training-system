package server.exception;

/**
 * يُرمى عندما يكون الطالب مسجّلاً مسبقاً (ENROLLED) أو مكتمل التسجيل (COMPLETED) في نفس الكورس.
 *
 * ملاحظة توحيد التسمية:
 * تم الإبقاء على اسم TraineeAlreadyEnrolledException كاسم تاريخي متوافق مع هيكل المشروع الحالي،
 * بينما تعتمد الكيانات والـ DTOs والخدمات الحالية مسمى Student / studentId.
 */
public class TraineeAlreadyEnrolledException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "STUDENT_ALREADY_ENROLLED";

    public TraineeAlreadyEnrolledException(String message) {
        super(message);
    }

    public TraineeAlreadyEnrolledException(String message, Throwable cause) {
        super(message, cause);
    }

    public TraineeAlreadyEnrolledException(long courseId, long studentId) {
        super("الطالب " + studentId + " مسجّل بالفعل في الكورس " + courseId);
    }
}
