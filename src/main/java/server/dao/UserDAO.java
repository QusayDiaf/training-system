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

import server.service.EnrollmentService.TransactionContext;
import shared.dto.*;
import shared.protocol.RoleChange;
import java.util.List;
import static server.database.JdbcHelper.*;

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

    public List<AccountDTO> directory(TransactionContext tx) {
        return query(tx, """
                SELECT u.id,u.first_name,u.last_name,u.email,s.id AS student_id,
                       i.id AS instructor_id,a.user_id IS NOT NULL AS is_admin
                FROM users u LEFT JOIN students s ON s.user_id=u.id
                LEFT JOIN instructors i ON i.user_id=u.id LEFT JOIN admins a ON a.user_id=u.id
                ORDER BY u.id
                """, r -> new AccountDTO(new UserDTO(r.getLong("id"), r.getString("first_name"),
                r.getString("last_name"), r.getString("email")), r.getObject("student_id",Long.class),
                r.getObject("instructor_id",Long.class),r.getBoolean("is_admin")));
    }

    public boolean isAdmin(TransactionContext tx,long id) {
        return !query(tx,CourseDAO.ADMIN + " FOR SHARE",r -> r.getLong(1),id).isEmpty();
    }

    public boolean hasAdmin() {
        return !read(db,"SELECT user_id FROM admins LIMIT 1",r -> r.getLong(1)).isEmpty();
    }

    public long create(TransactionContext tx, StudentRegistration data, String hash) {
        return insert(tx,"INSERT INTO users(first_name,last_name,email,password_hash) VALUES(?,?,?,?)",
                data.firstName(),data.lastName(),data.email(),hash);
    }

    public void addStudent(TransactionContext tx,long id) {
        update(tx,"INSERT INTO students(user_id,student_number) VALUES(?,?)", id, "K-" + id);
    }

    public void addInstructor(TransactionContext tx,long id) {
        update(tx,"INSERT INTO instructors(user_id) VALUES(?)",id);
    }

    public void addAdmin(TransactionContext tx,long id) {
        update(tx,"INSERT INTO admins(user_id) VALUES(?)", id);
    }

    public boolean lockUser(TransactionContext tx, long id) {
        return !query(tx,"SELECT id FROM users WHERE id=? FOR UPDATE",r -> r.getLong(1),id).isEmpty();
    }

    public void applyRoles(TransactionContext tx,RoleChange change) {
        long id = change.userId();
        boolean student = !query(tx,"SELECT id FROM students WHERE user_id=? FOR UPDATE",
                r -> r.getLong(1),id).isEmpty();
        boolean teacher = !query(tx,"SELECT id FROM instructors WHERE user_id=? FOR UPDATE",
                r -> r.getLong(1),id).isEmpty();
        boolean admin = !query(tx,"SELECT user_id FROM admins WHERE user_id=? FOR UPDATE",
                r -> r.getLong(1),id).isEmpty();
        // Foreign keys reject removal of profiles with assignments, grades or waiting tickets.
        if (student && !change.student()) update(tx,"DELETE FROM students WHERE user_id=?",id);
        if (teacher && !change.instructor()) update(tx,"DELETE FROM instructors WHERE user_id=?",id);
        if (admin && !change.admin()) update(tx,"DELETE FROM admins WHERE user_id=?",id);
        if (!student && change.student()) addStudent(tx,id);
        if (!teacher && change.instructor()) addInstructor(tx,id);
        if (!admin && change.admin()) addAdmin(tx,id);
    }

    private static User user(ResultSet r) throws SQLException {
        return new User(r.getLong("id"), r.getString("first_name"), r.getString("last_name"),
                r.getString("email"), r.getString("password_hash"));
    }
}
