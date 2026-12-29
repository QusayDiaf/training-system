package server.dao;

import shared.dto.EnrollmentDTO;
import server.entity.Enrollment;
import server.entity.TrainingCourse;
import server.exception.ResourceNotFoundException;
import server.exception.InvalidCourseException;
import server.service.EnrollmentService.AcademicRepository;
import server.service.EnrollmentService.TransactionContext;
import server.service.EnrollmentService.WaitlistEntryRecord;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;

import static server.database.JdbcHelper.query;
import static server.database.JdbcHelper.update;

public final class EnrollmentDAO implements AcademicRepository {
    /** One snapshot. A new queue ticket supersedes a previous cancellation. */
    static List<EnrollmentDTO> records(TransactionContext tx, boolean byCourse, long id) {
        String column = byCourse ? "course_id" : "student_id";
        String sql = """
                SELECT x.course_id,c.title,x.student_id,CONCAT(u.first_name,' ',u.last_name) AS student_name,
                       x.status,x.enrolled_at,x.final_score
                FROM (
                    SELECT e.course_id,e.student_id,e.status,e.enrolled_at,e.final_score
                    FROM enrolled_trainees e
                    WHERE e.%1$s=? AND NOT EXISTS (
                        SELECT 1 FROM waitlist_entries w
                        WHERE w.course_id=e.course_id AND w.student_id=e.student_id)
                    UNION ALL
                    SELECT w.course_id,w.student_id,'WAITLISTED',w.joined_at,NULL
                    FROM waitlist_entries w WHERE w.%1$s=?
                ) x
                JOIN training_courses c ON c.id=x.course_id
                JOIN students s ON s.id=x.student_id
                JOIN users u ON u.id=s.user_id
                ORDER BY x.course_id,x.student_id
                """.formatted(column);
        return query(tx,sql,r -> new EnrollmentDTO(r.getLong("course_id"),r.getString("title"),
                r.getLong("student_id"),r.getString("student_name"),r.getString("status"),
                r.getObject("enrolled_at",LocalDateTime.class),r.getBigDecimal("final_score")),id,id);
    }

    public List<EnrollmentDTO> forStudent(TransactionContext tx, long studentId) {
        return records(tx,false,studentId);
    }

    private static final String WAITLIST = """
            SELECT w.*, CONCAT(u.first_name,' ',u.last_name) AS student_name
            FROM waitlist_entries w JOIN students s ON s.id=w.student_id
            JOIN users u ON u.id=s.user_id WHERE w.course_id=?
            """;

    @Override
    public Optional<TrainingCourse> findCourseForUpdate(TransactionContext tx, long courseId) {
        return query(tx, "SELECT * FROM training_courses WHERE id=? FOR UPDATE",
                CourseDAO::course, courseId).stream().findFirst();
    }

    @Override
    public Optional<String> findStudentFullName(TransactionContext tx, long studentId) {
        return query(tx, """
                SELECT CONCAT(u.first_name,' ',u.last_name) FROM students s
                JOIN users u ON u.id=s.user_id WHERE s.id=?
                """, r -> r.getString(1), studentId).stream().findFirst();
    }

    @Override
    public boolean isAdminForUpdate(TransactionContext tx, long actorUserId) {
        return !query(tx, CourseDAO.ADMIN + " FOR SHARE", r -> r.getLong(1), actorUserId).isEmpty();
    }

    @Override
    public Set<Long> findPrerequisiteCourseIds(TransactionContext tx, long courseId) {
        var direct = new LinkedHashSet<>(query(tx, CourseDAO.PREREQUISITES, r -> r.getLong(1), courseId));
        if (!direct.isEmpty()) {
            // UNION DISTINCT ينهي البحث حتى مع دورة أدخلها استيراد خارجي.
            var cyclic = query(tx, """
                    WITH RECURSIVE paths(origin, dest) AS (
                        SELECT course_id, prerequisite_course_id FROM course_prerequisites WHERE course_id=?
                        UNION DISTINCT
                        SELECT p.dest, e.prerequisite_course_id FROM paths p
                        JOIN course_prerequisites e ON e.course_id=p.dest
                        UNION DISTINCT
                        SELECT p.origin, e.prerequisite_course_id FROM paths p
                        JOIN course_prerequisites e ON e.course_id=p.dest
                    )
                    SELECT 1 FROM paths WHERE origin=dest LIMIT 1
                    """, r -> r.getInt(1), courseId);
            if (!cyclic.isEmpty()) throw new InvalidCourseException("متطلبات دائرية.");
        }
        return direct;
    }

    @Override
    public Set<Long> findCompletedCourseIds(TransactionContext tx, long studentId) {
        return Set.copyOf(query(tx,
                "SELECT course_id FROM enrolled_trainees WHERE student_id=? AND status='COMPLETED'",
                r -> r.getLong(1), studentId));
    }

    @Override
    public Optional<Enrollment> findEnrollmentForUpdate(TransactionContext tx, long courseId, long studentId) {
        return query(tx, """
                SELECT * FROM enrolled_trainees WHERE course_id=? AND student_id=? FOR UPDATE
                """, EnrollmentDAO::enrollment, courseId, studentId).stream().findFirst();
    }

    @Override
    public int countEnrolledStudents(TransactionContext tx, long courseId) {
        return query(tx, "SELECT COUNT(*) FROM enrolled_trainees WHERE course_id=? AND status='ENROLLED'",
                r -> r.getInt(1), courseId).getFirst();
    }

    @Override
    public Enrollment insertEnrollment(TransactionContext tx, long courseId, long studentId, LocalDateTime enrolledAt) {
        update(tx, "INSERT INTO enrolled_trainees(course_id,student_id,enrolled_at) VALUES(?,?,?)",
                courseId, studentId, enrolledAt);
        return findEnrollmentForUpdate(tx, courseId, studentId).orElseThrow();
    }

    @Override
    public Enrollment updateEnrollmentStatus(TransactionContext tx, long courseId, long studentId,
                                             Enrollment.Status status, LocalDateTime timestamp) {
        if (status == Enrollment.Status.ENROLLED) {
            update(tx, """
                    UPDATE enrolled_trainees SET status='ENROLLED', enrolled_at=?, final_score=NULL
                    WHERE course_id=? AND student_id=? AND status='CANCELLED'
                    """, timestamp, courseId, studentId);
        } else {
            update(tx, "UPDATE enrolled_trainees SET status=? WHERE course_id=? AND student_id=? AND status='ENROLLED'",
                    status.name(), courseId, studentId);
        }
        Enrollment result = findEnrollmentForUpdate(tx, courseId, studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment", studentId));
        if (result.getStatus() != status) throw new IllegalStateException("Invalid enrollment transition");
        return result;
    }

    @Override
    public Optional<WaitlistEntryRecord> findWaitlistEntry(TransactionContext tx, long courseId, long studentId) {
        return query(tx, WAITLIST + " AND w.student_id=? FOR UPDATE OF w",
                EnrollmentDAO::ticket, courseId, studentId).stream().findFirst();
    }

    @Override
    public WaitlistEntryRecord enqueueWaitlist(TransactionContext tx, long courseId, long studentId,
                                              LocalDateTime joinedAt) {
        update(tx, "INSERT INTO waitlist_entries(course_id,student_id,joined_at) VALUES(?,?,?)",
                courseId, studentId, joinedAt);
        return findWaitlistEntry(tx, courseId, studentId).orElseThrow();
    }

    @Override
    public List<WaitlistEntryRecord> findWaitlistEntriesOrderedForUpdate(TransactionContext tx, long courseId) {
        return query(tx, WAITLIST + " ORDER BY w.id ASC FOR UPDATE OF w", EnrollmentDAO::ticket, courseId);
    }

    @Override
    public void deleteWaitlistEntry(TransactionContext tx, long waitlistEntryId) {
        if (update(tx, "DELETE FROM waitlist_entries WHERE id=?", waitlistEntryId) != 1) {
            throw new ResourceNotFoundException("WaitlistEntry", waitlistEntryId);
        }
    }

    @Override
    public void deleteWaitlistEntryByCourseAndStudent(TransactionContext tx, long courseId, long studentId) {
        update(tx, "DELETE FROM waitlist_entries WHERE course_id=? AND student_id=?", courseId, studentId);
    }

    @Override
    public boolean isInstructor(TransactionContext tx, long instructorId, long userId) {
        return !query(tx, "SELECT id FROM instructors WHERE id=? AND user_id=? FOR SHARE",
                r -> r.getLong(1), instructorId, userId).isEmpty();
    }

    @Override
    public boolean isStudent(TransactionContext tx, long studentId, long userId) {
        return !query(tx, "SELECT id FROM students WHERE id=? AND user_id=? FOR SHARE",
                r -> r.getLong(1), studentId, userId).isEmpty();
    }

    @Override
    public Enrollment saveScore(TransactionContext tx, long courseId, long studentId, java.math.BigDecimal score) {
        Enrollment.validateScore(score);
        update(tx, "UPDATE enrolled_trainees SET final_score=? WHERE course_id=? AND student_id=? AND status<>'CANCELLED'",
                score, courseId, studentId);
        return findEnrollmentForUpdate(tx, courseId, studentId).orElseThrow();
    }

    static Enrollment enrollment(ResultSet r) throws SQLException {
        return new Enrollment(r.getLong("course_id"), r.getLong("student_id"),
                Enrollment.Status.valueOf(r.getString("status")), r.getObject("enrolled_at", LocalDateTime.class),
                r.getBigDecimal("final_score"));
    }

    private static WaitlistEntryRecord ticket(ResultSet r) throws SQLException {
        return new WaitlistEntryRecord(r.getLong("id"), r.getLong("course_id"), r.getLong("student_id"),
                r.getString("student_name"), r.getObject("joined_at", LocalDateTime.class));
    }
}
