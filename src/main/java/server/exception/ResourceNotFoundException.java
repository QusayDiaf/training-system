package server.exception;

/**
 * يُرمى عند عدم العثور على مورد مطلوب (كورس، طالب، مستخدم، تسجيل).
 */
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "RESOURCE_NOT_FOUND";

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    public ResourceNotFoundException(String resourceType, long id) {
        super(resourceType + " غير موجود بالمعرّف: " + id);
    }
}
