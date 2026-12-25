package server.dao;

import org.junit.jupiter.api.Test;
import server.entity.*;
import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.security.SessionManager;
import server.service.EnrollmentService;
import java.time.Clock;
import java.time.ZoneOffset;
import server.exception.DataAccessException;
import server.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RepositoryIT extends MySqlFixture {
    @Test
    void servicesUseRealRepositories() {
        var queue = new EnrollmentQueueManager();
        var service = new EnrollmentService(new CourseLockRegistry(),queue,dao,transactions,
                Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        var sessions = new SessionManager();
        var a = sessions.createSession(102,"u2@example.org",2L,null,false);
        var b = sessions.createSession(103,"u3@example.org",3L,null,false);
        assertEquals(2L,service.enroll(a,1).enrollment().studentId());
        assertEquals(1,service.enroll(b,1).waitlistPosition());
        assertEquals(3L,service.cancelEnrollment(a,1).promotedEnrollment().studentId());
        assertEquals(0,queue.size(1));
        assertEquals(0,courses.findCourseById(1).orElseThrow().availableSeats());
        assertEquals(0,count("SELECT COUNT(*) FROM waitlist_entries"));
    }

    @Test
    void joinsAndNullableRoles() {
        var account = users.findByEmail("u1@example.org").orElseThrow();
        assertEquals(1L,account.studentId());
        assertEquals(31L,account.instructorId());
        assertTrue(account.isAdmin());
        assertEquals(hash,account.user().getPasswordHash());
        var admin = users.findByEmail("u12@example.org").orElseThrow();
        assertNull(admin.studentId());
        assertNull(admin.instructorId());
        assertTrue(admin.isAdmin());
        assertFalse(courses.isAdmin(102));
        assertTrue(courses.isAdmin(112));
        assertTrue(users.findByEmail("' OR 1=1 -- ").isEmpty());
        assertTrue(users.findUserById(999).isEmpty());
        assertEquals("S1",users.findStudentById(1).orElseThrow().getStudentNumber());
        assertNull(users.findInstructorById(31).orElseThrow().getSpecialization());
        assertEquals(111,users.findInstructorById(32).orElseThrow().getUser().getId());
        assertEquals("طالب رقم1",users.findUserById(101).orElseThrow().getFullName());
    }

    @Test
    void coursesAndPrerequisites() {
        sql("INSERT INTO course_prerequisites VALUES(2,1)");
        sql("INSERT INTO enrolled_trainees VALUES(1,1,'COMPLETED',?,87.25),(1,2,'ENROLLED',?,NULL)",now,now);
        var list = courses.findAllCourses();
        assertEquals(3,list.size());
        assertInstanceOf(TechnicalWorkshop.class,list.getFirst().course());
        assertEquals(0, list.getFirst().availableSeats());
        var course = courses.findCourseById(2).orElseThrow();
        assertInstanceOf(CertificationCourse.class,course.course());
        assertEquals("طالب رقم11",course.instructorName());
        assertTrue(course.course().isCertificateAccredited());
        assertEquals(now.plusDays(1),course.course().getRegistrationEnd());
        assertEquals(Set.of(1L),courses.findPrerequisiteCourseIds(2));
        assertEquals(new BigDecimal("87.25"),courses.findEnrollmentsByCourse(1).getFirst().enrollment().getFinalScore());
        transactions.executeInTransaction(tx -> {
            assertTrue(dao.isAdminForUpdate(tx,101));
            assertFalse(dao.isAdminForUpdate(tx,102));
            assertEquals(Set.of(1L),dao.findPrerequisiteCourseIds(tx,2));
            assertEquals(Set.of(1L),dao.findCompletedCourseIds(tx,1));
            assertEquals(1,dao.countEnrolledStudents(tx,1));
            assertEquals("طالب رقم2",dao.findStudentFullName(tx,2).orElseThrow());
            return null;
        });
    }

    @Test
    void cancelAndReactivate() {
        sql("INSERT INTO enrolled_trainees VALUES(1,1,'ENROLLED',?,0)",now);
        transactions.executeInTransaction(tx -> {
            var old = dao.updateEnrollmentStatus(tx,1,1,Enrollment.Status.CANCELLED,now.plusHours(1));
            assertEquals(now,old.getEnrolledAt());
            assertEquals(new BigDecimal("0.00"),old.getFinalScore());
            var active = dao.updateEnrollmentStatus(tx,1,1,Enrollment.Status.ENROLLED,now.plusHours(2));
            assertNull(active.getFinalScore());
            assertEquals(now.plusHours(2),active.getEnrolledAt());
            assertThrows(ResourceNotFoundException.class,
                    () -> dao.updateEnrollmentStatus(tx,1,9,Enrollment.Status.COMPLETED,now));
            return null;
        });
        assertEquals(1,count("SELECT COUNT(*) FROM enrolled_trainees"));
    }

    @Test
    void waitlistFifoAndDeletes() {
        transactions.executeInTransaction(tx -> {
            dao.findCourseForUpdate(tx,1).orElseThrow();
            var first = dao.enqueueWaitlist(tx,1,3,now);
            var second = dao.enqueueWaitlist(tx,1,2,now.minusDays(1));
            assertEquals(java.util.List.of(first,second),dao.findWaitlistEntriesOrderedForUpdate(tx,1));
            dao.deleteWaitlistEntry(tx,first.id());
            dao.deleteWaitlistEntryByCourseAndStudent(tx,1,2);
            assertTrue(dao.findWaitlistEntry(tx,1,2).isEmpty());
            return null;
        });
        assertEquals(0,count("SELECT COUNT(*) FROM waitlist_entries"));
    }

    @Test
    void repositoriesShareOneTransactionUntilCommit() throws Exception {
        Connection connection = courses.transactions().executeInTransaction(tx -> {
            dao.findCourseForUpdate(tx, 1).orElseThrow();
            dao.insertEnrollment(tx, 1, 2, now);
            assertEquals(1, courses.activeCount(tx, 1));
            assertEquals(0, courses.findCourseById(1).orElseThrow().activeEnrollmentCount());
            return tx.unwrap(Connection.class);
        });

        assertTrue(connection.isClosed());
        assertEquals(1, courses.findCourseById(1).orElseThrow().activeEnrollmentCount());
    }

    @Test
    void rollbackAndConnectionLifecycle() throws Exception {
        AtomicReference<Connection> ref = new AtomicReference<>();
        assertThrows(DataAccessException.class, () -> transactions.executeInTransaction(tx -> {
            ref.set(tx.unwrap(Connection.class));
            assertSame(ref.get(),tx.unwrap(Connection.class));
            assertFalse(assertDoesNotThrow(() -> ref.get().getAutoCommit()));
            dao.insertEnrollment(tx,1,2,now);
            return dao.insertEnrollment(tx,1,2,now);
        }));
        assertTrue(ref.get().isClosed());
        assertEquals(0,count("SELECT COUNT(*) FROM enrolled_trainees"));
        assertThrows(IllegalStateException.class, () -> transactions.executeInTransaction(tx -> {
            dao.enqueueWaitlist(tx,1,1,now);
            throw new IllegalStateException();
        }));
        assertEquals(0,count("SELECT COUNT(*) FROM waitlist_entries"));
    }
}
