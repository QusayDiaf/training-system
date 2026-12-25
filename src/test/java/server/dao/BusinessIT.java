package server.dao;

import at.favre.lib.crypto.bcrypt.BCrypt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.entity.TechnicalWorkshop;
import server.exception.*;
import server.security.SessionContext;
import server.security.SessionManager;
import server.service.AuthService;
import server.service.CourseService;
import server.service.EnrollmentService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BusinessIT extends MySqlFixture {
    private final SessionManager sessions = new SessionManager();
    private final EnrollmentQueueManager queue = new EnrollmentQueueManager();
    private final Clock clock = Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC);
    private final SessionContext owner = sessions.createSession(101,"u1@example.org",1L,31L,true);
    private final SessionContext admin = sessions.createSession(112,"u12@example.org",null,null,true);
    private final SessionContext instructor = sessions.createSession(111,"u11@example.org",null,32L,false);
    private final SessionContext second = student(2);
    private final SessionContext third = student(3);
    private EnrollmentService service;
    private CourseService catalog;

    @BeforeEach
    void wire() {
        service = new EnrollmentService(new CourseLockRegistry(),queue,dao,transactions,clock);
        catalog = new CourseService(courses,clock,service,Set.of(CourseService.Editor.ADMIN, CourseService.Editor.OWNER));
    }

    private SessionContext student(long id) {
        return sessions.createSession(100+id,"u"+id+"@example.org",id,null,false);
    }

    private TechnicalWorkshop workshop(long id, int capacity) {
        return new TechnicalWorkshop(id,"ورشة",31,capacity,now.minusDays(1),
                now.plusDays(1),now.plusDays(2),now.plusDays(3),false);
    }

    @Test
    void loginMultiRoleLogoutAndInvalidHash() {
        String secret = UUID.randomUUID().toString();
        sql("UPDATE users SET password_hash=? WHERE id=101", BCrypt.withDefaults().hashToString(4,secret.toCharArray()));
        var auth = new AuthService(users,sessions);
        assertThrows(UnauthorizedActionException.class, () -> auth.login("u1@example.org",secret+"x"));
        assertThrows(UnauthorizedActionException.class, () -> auth.login("absent@example.org",secret));
        assertThrows(UnauthorizedActionException.class, () -> auth.login("u2@example.org",secret));
        assertThrows(UnauthorizedActionException.class, () -> auth.login(null,secret));
        var login = auth.login(" U1@EXAMPLE.ORG ",secret);
        SessionContext active = login.session();
        assertTrue(active.isAdmin() && active.isInstructor() && active.isStudent());
        assertEquals(1,active.requireStudentId());
        assertEquals(31,active.requireInstructorId());
        assertEquals(login.user(),auth.getCurrentUser(active.sessionId()));
        auth.logout(active.sessionId());
        assertThrows(UnauthorizedActionException.class, () -> auth.requireAuthenticated(active.sessionId()));
        assertThrows(UnauthorizedActionException.class, () -> service.enroll(active,1));
        assertThrows(UnauthorizedActionException.class, () -> catalog.listCourseRoster(active,1));
    }

    @Test
    void revocationAndProfileReassignment() {
        service.enroll(second,2);
        assertEquals(1,catalog.listCourseRoster(owner,2).size());
        sql("DELETE FROM admins WHERE user_id=101");
        assertThrows(UnauthorizedActionException.class, () -> service.cancelEnrollmentByAdmin(owner,2,2));
        assertThrows(UnauthorizedActionException.class, () -> catalog.listCourseRoster(owner,2));
        assertThrows(UnauthorizedActionException.class, () -> catalog.updateCourse(owner,workshop(2,2),Set.of()));
        assertTrue(catalog.listCourseRoster(owner,1).isEmpty());
        assertEquals(1,service.enroll(owner,2).waitlistPosition());
        assertEquals(1,service.cancelEnrollmentByAdmin(admin,2,2).promotedEnrollment().studentId());
        sql("UPDATE students SET user_id=112 WHERE id=2");
        assertThrows(UnauthorizedActionException.class, () -> service.enroll(second,1));
    }

    @Test
    void courseManagementPermissionsAndDates() {
        assertThrows(UnauthorizedActionException.class, () -> new CourseService(courses,clock)
                .createCourse(owner,workshop(0,2),Set.of()));
        assertThrows(UnauthorizedActionException.class, () -> catalog.createCourse(second,workshop(0,1),Set.of()));
        assertThrows(UnauthorizedActionException.class, () -> catalog.updateCourse(instructor,workshop(1,1),Set.of()));
        long id = catalog.createCourse(owner,workshop(0,2),Set.of(2L));
        assertEquals(2,catalog.getCourseById(id).availableSeats());
        assertEquals(Set.of(2L),catalog.getPrerequisiteCourseIds(id));
        catalog.updateCourse(admin,workshop(id,3),Set.of(3L));
        assertEquals(3,catalog.getCourseById(id).capacity());
        assertEquals(Set.of(3L),catalog.getPrerequisiteCourseIds(id));
        assertThrows(ResourceNotFoundException.class, () -> catalog.updateCourse(admin,workshop(id,1),Set.of(999L)));
        assertEquals(3,catalog.getCourseById(id).capacity());
        assertThrows(IllegalArgumentException.class, () -> new TechnicalWorkshop(0,"x",31,1,
                now,now.plusDays(2),now.plusDays(1),now.plusDays(3),false));
        assertEquals(4,catalog.listOpenCourses().size());
        assertThrows(ResourceNotFoundException.class, () -> service.enroll(second,999));
    }

    @Test
    void cyclesAndCompletionRequirements() {
        catalog.updateCourse(owner,workshop(1,1),Set.of(2L));
        catalog.updateCourse(admin,workshop(2,1),Set.of(3L));
        assertThrows(InvalidCourseException.class, () -> catalog.updateCourse(admin,workshop(3,1),Set.of(1L)));
        assertThrows(InvalidCourseException.class, () -> catalog.updateCourse(admin,workshop(3,1),Set.of(3L)));
        assertTrue(catalog.getPrerequisiteCourseIds(3).isEmpty());
        service.enroll(second,3);
        assertThrows(PrerequisiteMissingException.class, () -> service.enroll(second,2));
        service.completeCourse(owner,3,2);
        assertEquals(2,service.enroll(second,2).enrollment().studentId());
    }

    @Test
    void capacityExpansionPromotesInOrderAndReductionRollsBack() {
        service.enroll(second,1);
        service.enroll(third,1);
        service.enroll(student(4),1);
        service.enroll(student(5),1);
        catalog.updateCourse(owner,workshop(1,3),Set.of());
        assertEquals(3,count("SELECT COUNT(*) FROM enrolled_trainees WHERE status='ENROLLED'"));
        assertEquals(5,queue.peekFirst(1).orElseThrow().studentId());
        assertEquals(0,queue.getAvailableSeats(1).orElseThrow());
        assertThrows(InvalidCourseException.class, () -> catalog.updateCourse(owner,workshop(1,2),Set.of(2L)));
        assertEquals(3,catalog.getCourseById(1).capacity());
        assertTrue(catalog.getPrerequisiteCourseIds(1).isEmpty());
    }

    @Test
    void gradeAuthorizationCompletionAndDuplicate() {
        service.enroll(second,1);
        assertThrows(UnauthorizedActionException.class, () -> service.setGrade(instructor,1,2,BigDecimal.ONE));
        assertThrows(UnauthorizedActionException.class, () -> service.completeCourse(admin,1,2));
        assertThrows(UnauthorizedActionException.class, () -> service.setGrade(second,1,2,BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> service.setGrade(owner,1,2,new BigDecimal("1.001")));
        assertThrows(IllegalArgumentException.class, () -> service.setGrade(owner,1,2,new BigDecimal("101")));
        assertEquals(new BigDecimal("0.00"),service.setGrade(owner,1,2,BigDecimal.ZERO).finalScore());
        service.setGrade(owner,1,2,new BigDecimal("100.00"));
        var done = service.completeCourse(owner,1,2);
        assertEquals("COMPLETED",done.status());
        assertEquals(new BigDecimal("100.00"),done.finalScore());
        assertThrows(TraineeAlreadyEnrolledException.class, () -> service.enroll(second,1));
        assertThrows(ResourceNotFoundException.class, () -> service.cancelEnrollment(second,1));
        assertThrows(IllegalStateException.class, () -> service.completeCourse(owner,1,2));
        service.enroll(owner,1);
        assertThrows(UnauthorizedActionException.class, () -> service.setGrade(owner,1,1,BigDecimal.TEN));
    }

    @Test
    void skippedCandidateRetainsPositionAndCanWithdraw() {
        service.enroll(second,1);
        service.enroll(third,1);
        assertEquals(1,service.enroll(third,1).waitlistPosition());
        assertEquals(2,service.enroll(student(4),1).waitlistPosition());
        sql("INSERT INTO course_prerequisites VALUES(1,2)");
        sql("INSERT INTO enrolled_trainees VALUES(2,4,'COMPLETED',?,NULL)",now);
        assertEquals(4,service.cancelEnrollment(second,1).promotedEnrollment().studentId());
        assertEquals(1,service.getWaitlistPosition(third,1).orElseThrow());
        assertTrue(service.cancelEnrollment(third,1).removedFromWaitlist());
        assertTrue(service.getWaitlistPosition(third,1).isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> service.cancelEnrollment(third,1));
    }

    @Test
    void previousScoreClearedOnPromotionAndReactivation() {
        service.enroll(second,1);
        service.setGrade(owner,1,2,BigDecimal.ONE);
        service.cancelEnrollment(second,1);
        assertThrows(IllegalStateException.class, () -> service.setGrade(owner,1,2,BigDecimal.ONE));
        assertNull(service.enroll(second,1).enrollment().finalScore());
        service.setGrade(owner,1,2,BigDecimal.ONE);
        service.enroll(third,1);
        service.cancelEnrollment(second,1);
        service.enroll(second,1);
        assertNull(service.cancelEnrollment(third,1).promotedEnrollment().finalScore());
    }

    @Test
    void originalLateCancellationPolicyAndWindowBoundaries() {
        sql("UPDATE training_courses SET registration_start=? WHERE id=1",now);
        service.enroll(second,1);
        service.enroll(third,1);
        sql("UPDATE training_courses SET registration_end=? WHERE id=2",now);
        assertThrows(RegistrationClosedException.class, () -> service.enroll(second,2));
        sql("UPDATE training_courses SET registration_start=? WHERE id=3",now.plusSeconds(1));
        assertThrows(RegistrationClosedException.class, () -> service.enroll(second,3));
        var late = new EnrollmentService(new CourseLockRegistry(),queue,dao,transactions,
                Clock.fixed(now.plusHours(49).toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        assertThrows(RegistrationClosedException.class, () -> late.enroll(student(4),1));
        assertEquals(3,late.cancelEnrollment(second,1).promotedEnrollment().studentId());
    }

    @Test
    void recoveryUsesCommittedDataOnly() {
        service.enroll(second,1);
        service.enroll(third,1);
        var restored = new EnrollmentQueueManager();
        var restarted = new EnrollmentService(new CourseLockRegistry(),restored,new EnrollmentDAO(),transactions,clock);
        restarted.restoreCourseState(1);
        assertEquals(queue.snapshot(1),restored.snapshot(1));
        assertEquals(queue.getAvailableSeats(1),restored.getAvailableSeats(1));
        assertTrue(new SessionManager().findSession(second.sessionId()).isEmpty());
        restored.markDirty(1);
        assertEquals(3,restarted.cancelEnrollment(second,1).promotedEnrollment().studentId());
        assertFalse(restored.needsReload(1));
        assertTrue(restored.snapshot(1).isEmpty());
    }

    @Test
    void importedCycleIsRejectedEvenWithCompletedDirectPrerequisite() {
        sql("INSERT INTO course_prerequisites VALUES(1,2),(2,3),(3,2)");
        sql("INSERT INTO enrolled_trainees VALUES(2,2,'COMPLETED',?,NULL)",now);
        assertThrows(InvalidCourseException.class, () -> service.enroll(second,1));
        assertEquals(0,count("SELECT COUNT(*) FROM enrolled_trainees WHERE course_id=1"));
    }
}
