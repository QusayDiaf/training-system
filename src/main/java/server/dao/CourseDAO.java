package server.dao;

import server.database.DatabaseConnection;
import shared.dto.EnrollmentDTO;
import server.database.JdbcTransactionRunner;
import server.entity.CertificationCourse;
import server.entity.TechnicalWorkshop;
import server.entity.TrainingCourse;
import server.service.CourseService.ManagementRepository;
import server.service.EnrollmentService.TransactionContext;
import server.service.EnrollmentService.TransactionRunner;
import server.exception.ResourceNotFoundException;
import server.service.CourseService.CourseSnapshot;
import server.service.CourseService.EnrollmentViewRecord;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;

import static server.database.JdbcHelper.insert;
import static server.database.JdbcHelper.query;
import static server.database.JdbcHelper.read;
import static server.database.JdbcHelper.update;

public final class CourseDAO implements ManagementRepository {
    private static final String COURSES = """
            SELECT c.*, CONCAT(u.first_name,' ',u.last_name) AS instructor_name,
                   (SELECT COUNT(*) FROM enrolled_trainees e
                    WHERE e.course_id=c.id AND e.status='ENROLLED') AS active_count
            FROM training_courses c JOIN instructors i ON i.id=c.instructor_id
            JOIN users u ON u.id=i.user_id
            """;
    static final String PREREQUISITES =
            "SELECT prerequisite_course_id FROM course_prerequisites WHERE course_id=? ORDER BY prerequisite_course_id";
    static final String ADMIN = "SELECT user_id FROM admins WHERE user_id=?";
    private final DatabaseConnection db;
    private final TransactionRunner transactions;

    public CourseDAO(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
        this.transactions = new JdbcTransactionRunner(db);
    }

    @Override
    public List<CourseSnapshot> findAllCourses() {
        return read(db, COURSES + " ORDER BY c.id", CourseDAO::snapshot);
    }

    @Override
    public Optional<CourseSnapshot> findCourseById(long courseId) {
        return read(db, COURSES + " WHERE c.id=?", CourseDAO::snapshot, courseId).stream().findFirst();
    }

    @Override
    public Set<Long> findPrerequisiteCourseIds(long courseId) {
        return new LinkedHashSet<>(read(db, PREREQUISITES, r -> r.getLong(1), courseId));
    }

    private static final String ROSTER = """
            SELECT e.*, CONCAT(u.first_name,' ',u.last_name) AS student_name
            FROM enrolled_trainees e JOIN students s ON s.id=e.student_id
            JOIN users u ON u.id=s.user_id WHERE e.course_id=? ORDER BY e.student_id
            """;

    private static EnrollmentViewRecord view(ResultSet r) throws SQLException {
        return new EnrollmentViewRecord(EnrollmentDAO.enrollment(r), r.getString("student_name"));
    }

    @Override
    public List<EnrollmentViewRecord> findEnrollmentsByCourse(long courseId) {
        return read(db, ROSTER, CourseDAO::view, courseId);
    }

    @Override
    public List<EnrollmentDTO> roster(TransactionContext tx, long courseId) {
        return EnrollmentDAO.records(tx,true,courseId);
    }

    @Override
    public TrainingCourse lockCourseForRead(TransactionContext tx, long courseId) {
        return query(tx, "SELECT * FROM training_courses WHERE id=? FOR SHARE",
                CourseDAO::course, courseId).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("TrainingCourse", courseId));
    }

    @Override
    public TransactionRunner transactions() {
        return transactions;
    }

    @Override
    public boolean isAdmin(TransactionContext tx, long userId) {
        return !query(tx, ADMIN + " FOR SHARE", r -> r.getLong(1), userId).isEmpty();
    }

    @Override
    public boolean ownsInstructor(TransactionContext tx, long userId, long instructorId) {
        return !query(tx, "SELECT id FROM instructors WHERE id=? AND user_id=? FOR SHARE",
                r -> r.getLong(1), instructorId, userId).isEmpty();
    }

    @Override
    public int activeCount(TransactionContext tx, long courseId) {
        return query(tx, "SELECT COUNT(*) FROM enrolled_trainees WHERE course_id=? AND status='ENROLLED'",
                r -> r.getInt(1), courseId).getFirst();
    }

    @Override
    public Map<Long, TrainingCourse> lockCatalog(TransactionContext tx) {
        Map<Long, TrainingCourse> result = new HashMap<>();
        for (TrainingCourse c : query(tx,
                "SELECT * FROM training_courses ORDER BY id FOR UPDATE", CourseDAO::course)) {
            result.put(c.getId(), c);
        }
        return result;
    }

    @Override
    public Map<Long, Set<Long>> prerequisites(TransactionContext tx) {
        Map<Long, Set<Long>> graph = new HashMap<>();
        var edges = query(tx, "SELECT course_id, prerequisite_course_id FROM course_prerequisites",
                r -> Map.entry(r.getLong(1), r.getLong(2)));
        for (var edge : edges) graph.computeIfAbsent(edge.getKey(), k -> new HashSet<>()).add(edge.getValue());
        return graph;
    }

    @Override
    public long save(TransactionContext tx, TrainingCourse course, Set<Long> required) {
        long id = course.getId();
        String fields = """
                title=?,course_type=?,instructor_id=?,capacity=?,registration_start=?,registration_end=?,
                start_date=?,end_date=?,is_certificate_accredited=?
                """;
        Object[] values = {course.getTitle(), course.getCourseType(), course.getInstructorId(), course.getCapacity(),
                course.getRegistrationStart(), course.getRegistrationEnd(), course.getStartDate(), course.getEndDate(),
                course.isCertificateAccredited()};
        if (id == 0) {
            id = insert(tx, "INSERT INTO training_courses SET " + fields, values);
        } else {
            Object[] params = Arrays.copyOf(values, values.length + 1);
            params[values.length] = id;
            update(tx, "UPDATE training_courses SET " + fields + " WHERE id=?", params);
            update(tx, "DELETE FROM course_prerequisites WHERE course_id=?", id);
        }
        for (long prerequisite : new TreeSet<>(required)) {
            update(tx, "INSERT INTO course_prerequisites(course_id,prerequisite_course_id) VALUES(?,?)", id, prerequisite);
        }
        return id;
    }

    @Override
    public boolean isAdmin(long userId) {
        return !read(db, ADMIN, r -> r.getLong(1), userId).isEmpty();
    }

    private static CourseSnapshot snapshot(ResultSet r) throws SQLException {
        return new CourseSnapshot(course(r), r.getString("instructor_name"), r.getInt("active_count"));
    }

    static TrainingCourse course(ResultSet r) throws SQLException {
        long id = r.getLong("id");
        String title = r.getString("title");
        long instructor = r.getLong("instructor_id");
        int capacity = r.getInt("capacity");
        LocalDateTime open = r.getObject("registration_start", LocalDateTime.class);
        LocalDateTime close = r.getObject("registration_end", LocalDateTime.class);
        LocalDateTime start = r.getObject("start_date", LocalDateTime.class);
        LocalDateTime end = r.getObject("end_date", LocalDateTime.class);
        boolean accredited = r.getBoolean("is_certificate_accredited");
        return switch (r.getString("course_type")) {
            case "TECHNICAL_WORKSHOP" ->
                    new TechnicalWorkshop(id, title, instructor, capacity, open, close, start, end, accredited);
            case "CERTIFICATION_COURSE" ->
                    new CertificationCourse(id, title, instructor, capacity, open, close, start, end, accredited);
            default -> throw new SQLException("Unknown course type");
        };
    }
}
