package server.exception;

import java.util.List;

/**
 * يُرمى عندما لا يكون الطالب قد أكمل (COMPLETED) المتطلبات السابقة المطلوبة للكورس.
 */
public class PrerequisiteMissingException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "PREREQUISITE_MISSING";

    private final List<Long> missingCourseIds;

    public PrerequisiteMissingException(String message) {
        super(message);
        this.missingCourseIds = List.of();
    }

    public PrerequisiteMissingException(String message, Throwable cause) {
        super(message, cause);
        this.missingCourseIds = List.of();
    }

    public PrerequisiteMissingException(long courseId, List<Long> missingCourseIds) {
        super("متطلبات سابقة غير مكتملة (COMPLETED) للكورس " + courseId + ": " + missingCourseIds);
        this.missingCourseIds = List.copyOf(missingCourseIds);
    }

    public List<Long> getMissingCourseIds() {
        return missingCourseIds;
    }
}
