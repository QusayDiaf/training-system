package server.exception;

public final class InvalidCourseException extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "INVALID_COURSE";

    public InvalidCourseException(String message) {
        super(message);
    }
}
