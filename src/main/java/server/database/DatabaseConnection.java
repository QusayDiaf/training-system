package server.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** إعدادات MySQL ومصدر الاتصالات. يغلق المستدعي كل اتصال يفتحه. */
public final class DatabaseConnection {
    public static final String CATALOG = "training_system_simple";
    public static final String LOCAL_URL = "jdbc:mysql://127.0.0.1:3306/" + CATALOG;
    private final String url;
    private final String user;
    private final String password;

    public DatabaseConnection() {
        this(System.getenv().getOrDefault("TRAINING_DB_URL",LOCAL_URL), System.getenv("TRAINING_DB_USER"),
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
}
