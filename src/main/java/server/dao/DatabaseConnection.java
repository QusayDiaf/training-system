package server.dao;

import server.exception.DataAccessException;
import server.service.EnrollmentService.TransactionCallback;
import server.service.EnrollmentService.TransactionContext;
import server.service.EnrollmentService.TransactionRunner;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class DatabaseConnection implements TransactionRunner {
    private final String url;
    private final String user;
    private final String password;

    public DatabaseConnection() {
        this(System.getenv("TRAINING_DB_URL"), System.getenv("TRAINING_DB_USER"),
                System.getenv("TRAINING_DB_PASSWORD"));
    }

    public DatabaseConnection(String url, String user, String password) {
        if (url == null || !url.startsWith("jdbc:mysql://") || user == null || user.isBlank()) {
            throw new IllegalArgumentException("Check TRAINING_DB_URL and TRAINING_DB_USER");
        }
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public Connection open() throws SQLException {
        return DriverManager.getConnection(url, user, password);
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
        try (Connection connection = open()) {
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

    @FunctionalInterface
    interface RowMapper<T> {
        T map(ResultSet row) throws SQLException;
    }

    <T> List<T> read(String sql, RowMapper<T> mapper, Object... parameters) {
        try (Connection connection = open()) {
            return query(connection, sql, mapper, parameters);
        } catch (SQLException e) {
            throw new DataAccessException(e);
        }
    }

    static Connection connection(TransactionContext tx) {
        return tx.unwrap(Connection.class);
    }

    static <T> List<T> query(Connection connection, String sql, RowMapper<T> mapper, Object... parameters) {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            try (ResultSet rows = statement.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rows.next()) result.add(mapper.map(rows));
                return List.copyOf(result);
            }
        } catch (SQLException e) {
            throw new DataAccessException(e);
        }
    }

    static int update(TransactionContext tx, String sql, Object... parameters) {
        try (PreparedStatement statement = connection(tx).prepareStatement(sql)) {
            bind(statement, parameters);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException(e);
        }
    }

    static long insert(TransactionContext tx, String sql, Object... parameters) {
        try (PreparedStatement statement = connection(tx).prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, parameters);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing generated key");
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new DataAccessException(e);
        }
    }

    private static void bind(PreparedStatement statement, Object[] parameters) throws SQLException {
        for (int i = 0; i < parameters.length; i++) statement.setObject(i + 1, parameters[i]);
    }
}
