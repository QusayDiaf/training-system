package server.dao;

import at.favre.lib.crypto.bcrypt.BCrypt;
import client.controller.AppException;
import client.network.ServerConnection;
import org.junit.jupiter.api.Test;
import server.network.*;
import server.security.SessionManager;
import java.util.Set;
import shared.dto.StudentRegistration;
import static client.controller.TrainingGateway.Role.*;
import shared.dto.CourseDTO;
import shared.protocol.*;
import java.net.*;
import java.time.LocalDateTime;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class NetworkIT extends MySqlFixture {
    @Test
    void desktopSetupPreservesExistingAccountsAndRunsOnlyOnce() throws Exception {
        sql("DELETE FROM admins");
        assertTrue(server.Setup.prepare(db));
        var first = new StudentRegistration("مالك","علي","owner@example.org");
        char[] password = "local password".toCharArray();
        assertThrows(server.exception.AccountException.class,
                () -> server.Setup.firstAdmin(db,first,"short".toCharArray()));
        server.Setup.firstAdmin(db,first,password);
        assertFalse(server.Setup.prepare(db));
        var auth = Services.start(db).auth();
        var session = auth.login(first.email(),new String(password)).session();
        assertTrue(session.isAdmin());
        assertFalse(session.isStudent());
        assertThrows(server.exception.AccountException.class,() -> server.Setup.firstAdmin(db,
                new StudentRegistration("آخر","علي","second@example.org"),password));
        assertEquals(1,count("SELECT COUNT(*) FROM admins"));
        assertEquals(13,count("SELECT COUNT(*) FROM users"));
    }

    @Test
    void accountsSurviveReconnectAndPermissionsAreEnforced() throws Exception {
        String password = "كلمة مرور محلية";
        sql("UPDATE users SET password_hash=? WHERE id=112",BCrypt.withDefaults().hashToString(4,password.toCharArray()));
        var services = Services.start(db);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor();
             var listener = new ServerSocket(0,10,InetAddress.getByName("127.0.0.1"))) {
            var server = pool.submit(() -> { Server.serve(listener,services); return null; });
            int port = listener.getLocalPort();
            try (var student = new ServerConnection(port); var admin = new ServerConnection(port)) {
                var identity = new StudentRegistration("ريم","سالم"," Reem@example.org ");
                assertThrows(AppException.class, () -> student.registerStudent(identity,"short".toCharArray()));
                student.registerStudent(identity,password.toCharArray());
                assertThrows(AppException.class, () -> student.registerStudent(identity,password.toCharArray()));
                assertEquals(1,count("SELECT COUNT(*) FROM users WHERE email='reem@example.org'"));
                assertThrows(AppException.class, () -> student.login(identity.email(),"wrong"));
                var account = student.login("REEM@example.org",password);
                assertEquals(Set.of(STUDENT),account.roles());
                assertNotEquals(account.id(),account.studentId());
                assertThrows(AppException.class, () -> student.changeRoles(account.id(),Set.of(ADMIN)));
                admin.login("u12@example.org",password);
                assertThrows(AppException.class, () -> admin.changeRoles(112,Set.of(STUDENT)));
                assertThrows(AppException.class, () -> admin.changeRoles(account.id(),Set.of()));
                assertThrows(AppException.class, () -> admin.changeRoles(101,Set.of(ADMIN)));
                assertEquals(13,admin.users().size());
                assertTrue(admin.users().contains(account));
                admin.changeRoles(account.id(),Set.of(TRAINER,STUDENT));
                assertTrue(assertThrows(AppException.class,student::courses).sessionExpired);
                var teacher = student.login(identity.email(),password);
                assertEquals(Set.of(STUDENT,TRAINER),teacher.roles());
                assertEquals(account.studentId(),teacher.studentId());
                assertTrue(admin.users().contains(teacher));
                var learner = new StudentRegistration("سارة","محمد","sara@example.org");
                var coach = new StudentRegistration("علي","سالم","ali@example.org");
                assertThrows(AppException.class, () -> student.createAccount(coach,password.toCharArray(),TRAINER));
                admin.createAccount(learner,password.toCharArray(),STUDENT);
                admin.createAccount(coach,password.toCharArray(),TRAINER);
                assertThrows(AppException.class, () -> admin.createAccount(coach,password.toCharArray(),STUDENT));
                assertEquals(15,admin.users().size());
                try (var created = new ServerConnection(port)) {
                    assertEquals(Set.of(STUDENT),created.login(learner.email(),password).roles());
                    assertThrows(AppException.class, () -> created.createAccount(
                            new StudentRegistration("سارة","سالم","other@example.org"),password.toCharArray(),TRAINER));
                    created.logout();
                    var newTeacher = created.login(coach.email(),password);
                    assertEquals(Set.of(TRAINER),newTeacher.roles());
                    assertTrue(admin.users().contains(newTeacher));
                }
                var t = LocalDateTime.now().withNano(0);
                admin.saveCourse(new CourseDTO(0,"دورة جديدة","TECHNICAL_WORKSHOP",teacher.instructorId(),
                        "",1,1,t.minusDays(1),t.plusDays(1),t.plusDays(2),t.plusDays(3),false,true),Set.of());
                assertThrows(AppException.class, () -> admin.changeRoles(account.id(),Set.of(STUDENT)));
                assertTrue(admin.users().contains(teacher));
                student.logout();
                admin.logout();
            }
            listener.close();
            server.get(5,TimeUnit.SECONDS);
        }
    }

    @Test
    void realSocketsShareSeatsButNotIdentities() throws Exception {
        String password = "test-network";
        sql("UPDATE users SET password_hash=?", BCrypt.withDefaults().hashToString(4,password.toCharArray()));
        var t = LocalDateTime.now().withNano(0);
        sql("UPDATE training_courses SET registration_start=?,registration_end=?,start_date=?,end_date=?",
                t.minusDays(1),t.plusDays(1),t.plusDays(2),t.plusDays(3));
        var sessions = new SessionManager();
        var services = Services.start(db,sessions);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor();
             var listener = new ServerSocket(0,10, InetAddress.getByName("127.0.0.1"))) {
            var server = pool.submit(() -> { Server.serve(listener,services); return null; });
            int port = listener.getLocalPort();
            try (var a = new ServerConnection(port); var b = new ServerConnection(port);
                 var staff = new ServerConnection(port); var admin = new ServerConnection(port)) {
                a.connect();
                assertTrue(a.sendRequest(Request.forCourse(Action.GET_COURSES,null)).isSessionExpired());
                assertThrows(AppException.class, () -> a.login("u2@example.org","wrong"));
                a.login("u2@example.org",password);
                b.login("u3@example.org",password);
                assertThrows(AppException.class, a::users);
                assertThrows(AppException.class, () -> a.roster(1));
                assertEquals(3,a.courses().size());
                assertTrue(a.sendRequest(Request.forCourse(Action.GET_CURRENT_USER,null)).isSuccess());
                assertTrue(a.sendRequest(Request.forCourse(Action.GET_COURSE_BY_ID,1L)).isSuccess());
                assertEquals("INVALID_REQUEST",a.sendRequest(Request.forCourse(Action.ENROLL,null)).getErrorCode());
                var gate = new CyclicBarrier(2);
                var first = pool.submit(() -> { gate.await(); return a.enroll(1); });
                var second = pool.submit(() -> { gate.await(); return b.enroll(1); });
                boolean aWon = first.get().equals("ENROLLED");
                assertEquals(aWon ? "WAITLISTED" : "ENROLLED", second.get());
                var winner = aWon ? a : b;
                var next = aWon ? b : a;
                long student = aWon ? 3 : 2;
                assertEquals(1,next.waitlistPosition(1));
                assertEquals("ENROLLED",winner.myEnrollments().getFirst().status());
                assertEquals(1,count("SELECT COUNT(*) FROM enrolled_trainees WHERE course_id=1"));
                assertEquals("WAITLISTED",next.myEnrollments().getFirst().status());
                var teacher = staff.login("u1@example.org",password);
                assertEquals(Set.of(ADMIN,TRAINER,STUDENT),teacher.roles());
                assertEquals(101,teacher.id());
                assertEquals(31,teacher.instructorId());
                assertEquals(1,teacher.studentId());
                assertTrue(staff.roster(1).stream().anyMatch(e -> e.status().equals("WAITLISTED")));
                winner.cancel(1);
                assertEquals("CANCELLED",winner.myEnrollments().getFirst().status());
                assertEquals("ENROLLED",next.myEnrollments().getFirst().status());
                // Rejoining a full course replaces a previous cancellation with one visible ticket.
                assertEquals("WAITLISTED",winner.enroll(1));
                assertEquals(1,winner.myEnrollments().size());
                assertEquals("WAITLISTED",winner.myEnrollments().getFirst().status());
                assertEquals(2,staff.roster(1).size());
                staff.removeStudent(1,winner.myEnrollments().getFirst().studentId());
                assertEquals("CANCELLED",winner.myEnrollments().getFirst().status());
                winner.logout();
                assertEquals(2,staff.roster(1).size());
                assertTrue(staff.roster(1).stream().anyMatch(e -> e.studentId() == student && e.status().equals("ENROLLED")));
                staff.grade(1,student,89.25);
                staff.complete(1,student);
                assertEquals(89.25,next.myEnrollments().getFirst().finalScore().doubleValue());
                admin.login("u12@example.org",password);
                assertFalse(admin.users().isEmpty());
                admin.saveCourse(new CourseDTO(0,"شبكات","TECHNICAL_WORKSHOP",31,"",2,2,
                        t,t.plusDays(1),t.plusDays(2),t.plusDays(3),false,true),Set.of(1L,2L));
                var course = admin.courses().stream().filter(c -> c.title().equals("شبكات")).findFirst().orElseThrow();
                assertEquals(Set.of(1L,2L),Set.copyOf(next.prerequisites(course.id())));
                admin.saveCourse(new CourseDTO(course.id(),course.title(),course.courseType(),31,"",2,2,
                        t.toLocalDate().atStartOfDay(),t.plusDays(1),t.plusDays(2),t.plusDays(3),false,true),Set.of());
                assertEquals(t.toLocalDate().atStartOfDay(),admin.courses().stream().filter(c -> c.id()==course.id()).findFirst().orElseThrow().registrationStart());
                assertTrue(next.prerequisites(course.id()).isEmpty());
                next.enroll(3);
                admin.removeStudent(3,student);
                assertTrue(next.myEnrollments().stream().anyMatch(e -> e.courseId()==3 && e.status().equals("CANCELLED")));
                sql("DELETE FROM admins WHERE user_id=112");
                assertThrows(AppException.class,admin::users);
            }
            listener.close();
            server.get(5,TimeUnit.SECONDS);
            assertEquals(0,sessions.activeSessionCount());
        }
    }
}
