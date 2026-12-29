package server;

import server.dao.UserDAO;
import server.database.*;
import server.exception.AccountException;
import server.service.AccountService;
import shared.dto.StudentRegistration;
import java.io.Console;
import java.io.EOFException;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.Arrays;
import java.util.Set;

public final class Setup {
    private static final Set<String> TABLES = Set.of("users", "students", "instructors", "admins",
            "training_courses", "course_prerequisites", "enrolled_trainees", "waitlist_entries");

    static void initialize(DatabaseConnection db) throws Exception {
        if (prepare(db)) promptAdmin(db);
    }

    /** Validate the selected catalog without altering an existing schema. */
    public static boolean prepare(DatabaseConnection db) throws Exception {
        try (var connection = db.open(); var st = connection.createStatement()) {
            if (connection.getCatalog() == null) throw new SQLException("Select a database in TRAINING_DB_URL");
            try (var lock = st.executeQuery("SELECT GET_LOCK(CONCAT('kairos-',LEFT(DATABASE(),54)),5)")) {
                if (!lock.next() || lock.getInt(1) != 1) throw new SQLException("Setup is already running");
            }
            var tables = new java.util.HashSet<String>();
            try (var rs = st.executeQuery("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE()")) {
                while (rs.next()) tables.add(rs.getString(1));
            }
            if (tables.isEmpty()) {
                try (var in = Setup.class.getResourceAsStream("/database/schema.sql")) {
                    if (in == null) throw new IllegalStateException("Missing database/schema.sql");
                    for (String sql : new String(in.readAllBytes(),StandardCharsets.UTF_8).split(";"))
                        if (!sql.isBlank()) st.execute(sql);
                }
            } else if (!tables.containsAll(TABLES)) {
                throw new SQLException("Incomplete or unrelated schema. Choose an empty database or a complete Kairos schema.");
            }
            try (var columns = st.executeQuery("SELECT first_name,last_name,email,password_hash FROM users LIMIT 0")) {
                return !new UserDAO(db).hasAdmin();
            }
        }
    }

    public static void firstAdmin(DatabaseConnection db, StudentRegistration data, char[] password) {
        String hash = AccountService.hashPassword(data,password);
        new JdbcTransactionRunner(db).executeInTransaction(tx -> {
            var connection = tx.unwrap(Connection.class);
            try (var statement = connection.createStatement();
                 var lock = statement.executeQuery("SELECT GET_LOCK(CONCAT('kairos-',LEFT(DATABASE(),54)),5)")) {
                if (!lock.next() || lock.getInt(1) != 1) throw new AccountException("تجري تهيئة القاعدة. أعد المحاولة.");
            } catch (SQLException e) {
                throw new server.exception.DataAccessException(e);
            }
            // The named lock remains held until this transaction's connection closes.
            var users = new UserDAO(db);
            if (users.hasAdmin()) throw new AccountException("تم إعداد المشرف. أعد فتح كايروس لتسجيل الدخول.");
            if (users.findByEmail(data.email()).isPresent()) throw new AccountException("البريد مستخدم. اختر بريداً آخر.");
            long id = users.create(tx,data,hash);
            users.addAdmin(tx,id);
            return null;
        });
    }

    private static void promptAdmin(DatabaseConnection db) throws Exception {
        Console console = System.console();
        if (console == null) throw new IllegalStateException("Run --setup in an interactive terminal.");
        console.printf("%nكايروس | إنشاء حساب المشرف الأول%n");
        while (true) {
            var data = new StudentRegistration(input(console,"الاسم الأول"),input(console,"اسم العائلة"),
                    input(console,"البريد الإلكتروني"));
            char[] password = console.readPassword("كلمة المرور (8 أحرف على الأقل) > ");
            char[] confirm = console.readPassword("تأكيد كلمة المرور > ");
            try {
                if (password == null || confirm == null) throw new EOFException();
                if (!Arrays.equals(password,confirm)) throw new AccountException("كلمتا المرور غير متطابقتين.");
                firstAdmin(db,data,password);
                console.printf("تم إنشاء المشرف. يمكنك تسجيل الدخول الآن.%n");
                return;
            } catch (AccountException invalid) {
                console.printf("%s%n",invalid.getMessage());
            } finally {
                if (password != null) Arrays.fill(password,'\0');
                if (confirm != null) Arrays.fill(confirm,'\0');
            }
        }
    }

    private static String input(Console console,String label) throws EOFException {
        String line = console.readLine("%s > ",label);
        if (line == null) throw new EOFException();
        return line;
    }
}
