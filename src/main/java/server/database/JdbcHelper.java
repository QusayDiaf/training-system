package server.database;

import server.exception.DataAccessException;
import server.service.EnrollmentService.TransactionContext;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** تنفيذ SQL وربط القيم وتحويل الصفوف. تبقى الاستعلامات الخاصة بالجداول في DAO. */
public final class JdbcHelper {
    private JdbcHelper() {}

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet row) throws SQLException;
    }

    /** قراءة مستقلة تفتح اتصالها وتغلقه بعد تحويل النتائج. */
    public static <T> List<T> read(DatabaseConnection db, String sql, RowMapper<T> mapper, Object... parameters) {
        try (Connection connection = db.open()) {
            return query(connection, sql, mapper, parameters);
        } catch (SQLException e) {
            throw new DataAccessException(e);
        }
    }

    /** تستخدم استعلامات المعاملة اتصالها الحالي دون فتح اتصال آخر أو إغلاقه. */
    public static <T> List<T> query(TransactionContext tx, String sql, RowMapper<T> mapper, Object... parameters) {
        return query(connection(tx), sql, mapper, parameters);
    }

    private static Connection connection(TransactionContext tx) {
        return tx.unwrap(Connection.class);
    }

    private static <T> List<T> query(Connection connection, String sql, RowMapper<T> mapper, Object... parameters) {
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

    public static int update(TransactionContext tx, String sql, Object... parameters) {
        try (PreparedStatement statement = connection(tx).prepareStatement(sql)) {
            bind(statement, parameters);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException(e);
        }
    }

    public static long insert(TransactionContext tx, String sql, Object... parameters) {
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
