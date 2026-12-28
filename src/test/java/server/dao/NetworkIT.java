package server.dao;

import at.favre.lib.crypto.bcrypt.BCrypt;
import client.controller.AppException;
import client.network.ServerConnection;
import org.junit.jupiter.api.Test;
import server.network.*;
import server.security.SessionManager;
import server.service.AuthService;
import shared.dto.CourseDTO;
import shared.protocol.*;
import java.net.*;
import java.time.LocalDateTime;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class NetworkIT extends MySqlFixture {
    @Test
    void realSocketsShareSeatsButNotIdentities() throws Exception {
        String password = "test-network";
        sql("UPDATE users SET password_hash=?", BCrypt.withDefaults().hashToString(4,password.toCharArray()));
        var t = LocalDateTime.now().withNano(0);
        sql("UPDATE training_courses SET registration_start=?,registration_end=?,start_date=?,end_date=?",
                t.minusDays(1),t.plusDays(1),t.plusDays(2),t.plusDays(3));
        var state = Services.start(db);
        var sessions = new SessionManager();
        var services = new Services(new AuthService(users,sessions),state.courses(),state.enrollment(),state.portal());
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
                winner.cancel(1);
                assertTrue(winner.myEnrollments().isEmpty());
                winner.logout();
                assertEquals("ENROLLED",next.myEnrollments().getFirst().status());
                staff.login("u1@example.org",password);
                assertEquals(3,staff.profiles().size());
                assertEquals(1,staff.roster(1).size());
                assertEquals(student,staff.roster(1).getFirst().studentId());
                staff.grade(1,student,89.25);
                staff.complete(1,student);
                assertEquals(89.25,next.myEnrollments().getFirst().finalScore().doubleValue());
                admin.login("u12@example.org",password);
                assertFalse(admin.users().isEmpty());
                admin.saveCourse(new CourseDTO(0,"شبكات","TECHNICAL_WORKSHOP",31,"",2,2,
                        t,t.plusDays(1),t.plusDays(2),t.plusDays(3),false,true),1L);
                var course = admin.courses().stream().filter(c -> c.title().equals("شبكات")).findFirst().orElseThrow();
                assertEquals(1L,next.prerequisites(course.id()).getFirst());
                admin.saveCourse(new CourseDTO(course.id(),course.title(),course.courseType(),31,"",2,2,
                        t.toLocalDate().atStartOfDay(),t.plusDays(1),t.plusDays(2),t.plusDays(3),false,true),null);
                assertEquals(t,admin.courses().stream().filter(c -> c.id()==course.id()).findFirst().orElseThrow().registrationStart());
                assertTrue(next.prerequisites(course.id()).isEmpty());
                next.enroll(3);
                admin.removeStudent(3,student);
                assertTrue(next.myEnrollments().stream().noneMatch(e -> e.courseId()==3));
                sql("DELETE FROM admins WHERE user_id=112");
                assertThrows(AppException.class,admin::users);
            }
            listener.close();
            server.get(5,TimeUnit.SECONDS);
            assertEquals(0,sessions.activeSessionCount());
        }
    }
}
