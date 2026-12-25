package server.exception;

import java.sql.SQLException;

public final class DataAccessException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public static final String ERROR_CODE = "DATABASE_ERROR";

    private final boolean commitAttempted;

    public DataAccessException(SQLException cause) {
        this(cause, false);
    }

    public DataAccessException(SQLException cause, boolean commitAttempted) {
        super("تعذر إتمام عملية قاعدة البيانات.", cause);
        this.commitAttempted = commitAttempted;
    }

    public boolean wasCommitAttempted() {
        return commitAttempted;
    }
}
