package server.database;

import server.exception.DataAccessException;
import server.service.EnrollmentService.TransactionCallback;
import server.service.EnrollmentService.TransactionContext;
import server.service.EnrollmentService.TransactionRunner;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

/** يمرّر اتصالاً واحداً لكل عمليات المعاملة، ثم يتولى الحفظ أو التراجع وإغلاق الاتصال. */
public final class JdbcTransactionRunner implements TransactionRunner {
    private final DatabaseConnection db;

    public JdbcTransactionRunner(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    private record Context(Connection connection) implements TransactionContext {
        @Override
        public <T> T unwrap(Class<T> type) {
            if (type != Connection.class) throw new IllegalArgumentException("Expected JDBC Connection");
            return type.cast(connection);
        }
    }

    @Override
    public <T> T executeInTransaction(TransactionCallback<T> callback) {
        Objects.requireNonNull(callback);
        boolean commitAttempted = false;
        try (Connection connection = db.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T value = callback.apply(new Context(connection));
                commitAttempted = true;
                connection.commit();
                return value;
            } catch (SQLException | RuntimeException | Error failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        } catch (SQLException failure) {
            throw new DataAccessException(failure, commitAttempted);
        }
    }
}
