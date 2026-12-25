package server;

import at.favre.lib.crypto.bcrypt.BCrypt;
import server.database.DatabaseConnection;
import server.database.JdbcTransactionRunner;
import server.security.SessionContext;
import server.service.AuthService;
import server.service.EnrollmentService.TransactionContext;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static server.database.JdbcHelper.insert;
import static server.database.JdbcHelper.update;

/** بيانات محلية للتجربة فقط. لا نقرأ عنوان قاعدة التطبيق ولا نعيد ضبط أي جدول. */
final class DemoData {
    static final String SCHEMA = "training_system_demo";

    private DemoData() {}

    static DatabaseConnection prepare() throws IOException, SQLException {
        int port = Integer.parseInt(System.getenv().getOrDefault("TRAINING_TEST_DB_PORT", "3306"));
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid TRAINING_TEST_DB_PORT");
        var db = new DatabaseConnection(
                "jdbc:mysql://127.0.0.1:" + port + "/" + SCHEMA + "?createDatabaseIfNotExist=true",
                System.getenv().getOrDefault("TRAINING_TEST_DB_USER", "root"),
                System.getenv("TRAINING_TEST_DB_PASSWORD"));
        try (var stream = schemaStream()) {
            String schema = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            try (var connection = db.open(); var statement = connection.createStatement()) {
                if (!SCHEMA.equals(connection.getCatalog())) throw new SQLException("Unexpected demo database");
                for (String ddl : schema.split(";")) {
                    if (ddl.isBlank()) continue;
                    if (!ddl.strip().startsWith("CREATE TABLE ")) throw new IOException("Unexpected schema command");
                    statement.execute(ddl.strip().replaceFirst("^CREATE TABLE ", "CREATE TABLE IF NOT EXISTS "));
                }
            }
        }
        return db;
    }

    private static InputStream schemaStream() throws IOException {
        // يدعم أيضاً التشغيل المباشر من جذر المشروع في IntelliJ قبل نسخ موارد Maven.
        var resource = DemoData.class.getResourceAsStream("/database/schema.sql");
        return resource != null ? resource : Files.newInputStream(Path.of("database/schema.sql"));
    }

    record Accounts(SessionContext admin, SessionContext teacher, SessionContext otherTeacher,
                    List<SessionContext> students) {}

    // لا توجد خدمة لإنشاء الحسابات حالياً. بعد تجهيزها تمر كل العمليات عبر الخدمات.
    static Accounts seedAccounts(JdbcTransactionRunner transactions, AuthService auth, String batch) {
        String password = UUID.randomUUID().toString();
        String hash = BCrypt.withDefaults().hashToString(10, password.toCharArray());
        String suffix = "." + batch + "@example.invalid";
        List<String> names = List.of("سالم", "مريم", "علي");
        transactions.executeInTransaction(tx -> {
            long admin = user(tx, "هدى", "admin" + suffix, hash);
            update(tx, "INSERT INTO admins(user_id) VALUES(?)", admin);
            long teacher = user(tx, "أحمد", "teacher" + suffix, hash);
            long other = user(tx, "سارة", "other" + suffix, hash);
            update(tx, "INSERT INTO instructors(user_id,specialization) VALUES(?,?),(?,?)",
                    teacher, "Java", other, "SQL");
            for (int i = 0; i < names.size(); i++) {
                long id = user(tx, names.get(i), "student" + i + suffix, hash);
                update(tx, "INSERT INTO students(user_id,student_number) VALUES(?,?)", id, batch + "-" + (i + 1));
            }
            return null;
        });

        var students = new java.util.ArrayList<SessionContext>();
        for (int i = 0; i < names.size(); i++) {
            students.add(auth.login("student" + i + suffix, password).session());
        }
        return new Accounts(auth.login("admin" + suffix, password).session(),
                auth.login("teacher" + suffix, password).session(),
                auth.login("other" + suffix, password).session(), List.copyOf(students));
    }

    private static long user(TransactionContext tx, String name, String email, String hash) {
        return insert(tx, "INSERT INTO users(first_name,last_name,email,password_hash) VALUES(?,?,?,?)",
                name, "تجريبي", email, hash);
    }
}
