package server.exception;

/**
 * يُرمى عند محاولة تنفيذ عملية بدون جلسة صالحة أو بصلاحية غير كافية.
 */
public class UnauthorizedActionException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "UNAUTHORIZED_ACTION";

    public UnauthorizedActionException(String message) {
        super(message);
    }

    public UnauthorizedActionException(String message, Throwable cause) {
        super(message, cause);
    }
}
