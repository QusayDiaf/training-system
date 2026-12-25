package server.dao;

import server.database.DatabaseConnection;
import server.entity.Instructor;
import server.entity.Student;
import server.entity.User;
import server.service.AuthService.AuthAccount;
import server.service.AuthService.AuthRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

import static server.database.JdbcHelper.read;

public final class UserDAO implements AuthRepository {
    private final DatabaseConnection db;

    public UserDAO(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public Optional<AuthAccount> findByEmail(String normalizedEmail) {
        return read(db, """
                SELECT u.*, s.id AS student_id, i.id AS instructor_id, a.user_id IS NOT NULL AS is_admin
                FROM users u LEFT JOIN students s ON s.user_id=u.id
                LEFT JOIN instructors i ON i.user_id=u.id LEFT JOIN admins a ON a.user_id=u.id
                WHERE u.email=?
                """, r -> new AuthAccount(user(r), r.getObject("student_id", Long.class),
                r.getObject("instructor_id", Long.class), r.getBoolean("is_admin")), normalizedEmail)
                .stream().findFirst();
    }

    @Override
    public Optional<User> findUserById(long userId) {
        return read(db, "SELECT * FROM users WHERE id=?", UserDAO::user, userId).stream().findFirst();
    }

    public Optional<Student> findStudentById(long studentId) {
        return read(db, """
                SELECT u.*, s.student_number FROM students s JOIN users u ON s.user_id=u.id WHERE s.id=?
                """, r -> new Student(studentId, user(r), r.getString("student_number")), studentId)
                .stream().findFirst();
    }

    public Optional<Instructor> findInstructorById(long instructorId) {
        return read(db, """
                SELECT u.*, i.specialization FROM instructors i JOIN users u ON i.user_id=u.id WHERE i.id=?
                """, r -> new Instructor(instructorId, user(r), r.getString("specialization")), instructorId)
                .stream().findFirst();
    }

    private static User user(ResultSet r) throws SQLException {
        return new User(r.getLong("id"), r.getString("first_name"), r.getString("last_name"),
                r.getString("email"), r.getString("password_hash"));
    }
}
