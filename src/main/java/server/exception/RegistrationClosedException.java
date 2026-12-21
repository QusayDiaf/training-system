package server.exception;

/**
 * يُرمى عندما يكون التسجيل في الكورس مغلقاً (قبل البداية أو بعد النهاية).
 */
public class RegistrationClosedException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "REGISTRATION_CLOSED";

    public RegistrationClosedException(String message) {
        super(message);
    }

    public RegistrationClosedException(String message, Throwable cause) {
        super(message, cause);
    }

    public RegistrationClosedException(long courseId) {
        super("التسجيل مغلق حالياً للكورس رقم: " + courseId);
    }
}
