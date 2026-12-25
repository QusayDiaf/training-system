package server.dao;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import server.database.DatabaseConnection;
import server.database.JdbcHelper;
import server.database.JdbcTransactionRunner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.UUID;

abstract class MySqlFixture {
    // Only this test instance's newly created schema can be removed.
    private final String schema = "training_test_" + UUID.randomUUID().toString().replace("-", "");
    private final String base = "jdbc:mysql://127.0.0.1:" + Integer.parseInt(
            System.getenv().getOrDefault("TRAINING_TEST_DB_PORT", "3306")) + "/";
    private boolean created;
    protected DatabaseConnection db;
    protected JdbcTransactionRunner transactions;
    protected final EnrollmentDAO dao = new EnrollmentDAO();
    protected CourseDAO courses;
    protected UserDAO users;
    protected final LocalDateTime now = LocalDateTime.of(2026,12,25,12,0);
    protected final String hash = UUID.randomUUID().toString();

    private DatabaseConnection database(String name) {
        return new DatabaseConnection(base + name, System.getenv("TRAINING_TEST_DB_USER"),
                System.getenv("TRAINING_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void prepare() throws Exception {
        try (Connection c = database("").open(); Statement st = c.createStatement()) {
            st.execute("CREATE DATABASE " + schema + " CHARACTER SET utf8mb4");
            created = true;
        }
        db = database(schema);
        transactions = new JdbcTransactionRunner(db);
        courses = new CourseDAO(db);
        users = new UserDAO(db);
        try (Connection c = db.open(); Statement st = c.createStatement()) {
            for (String ddl : Files.readString(Path.of("database/schema.sql")).split(";")) {
                if (!ddl.isBlank()) st.execute(ddl);
            }
        }
        transactions.executeInTransaction(tx -> {
            for (int i=1; i<=12; i++) {
                JdbcHelper.update(tx,"INSERT INTO users VALUES(?,?,?,?,?)",
                        100+i,"طالب","رقم"+i,"u"+i+"@example.org",hash);
                if (i<=10) JdbcHelper.update(tx,"INSERT INTO students VALUES(?,?,?)",i,100+i,"S"+i);
            }
            JdbcHelper.update(tx,"INSERT INTO instructors VALUES(31,101,NULL),(32,111,'Java')");
            JdbcHelper.update(tx,"INSERT INTO admins(user_id) VALUES(101),(112)");
            for (int id=1; id<=3; id++) {
                JdbcHelper.update(tx,"INSERT INTO training_courses VALUES(?,?,?,?,?,?,?,?,?,?)",
                        id, "Course "+id, id==2 ? "CERTIFICATION_COURSE" : "TECHNICAL_WORKSHOP",
                        id==2 ? 32 : 31, 1, now.minusDays(1),now.plusDays(1),now.plusDays(2),now.plusDays(3),id==2);
            }
            return null;
        });
    }

    protected void sql(String sql, Object... args) {
        transactions.executeInTransaction(tx -> JdbcHelper.update(tx,sql,args));
    }

    protected int count(String sql) {
        return JdbcHelper.read(db, sql, r -> r.getInt(1)).getFirst();
    }

    @AfterEach
    void cleanup() throws SQLException {
        if (created) {
            try (Connection c = database("").open(); Statement st = c.createStatement()) {
                st.execute("DROP DATABASE " + schema);
            }
        }
    }
}
