package server.network;

import server.concurrency.*;
import server.dao.*;
import server.database.*;
import server.security.SessionManager;
import server.service.*;
import java.time.Clock;
import java.util.Set;

/** Construct once per server, never per client. */
public record Services(AuthService auth, CourseService courses, EnrollmentService enrollment, PortalQueries portal, AccountService accounts) {
    public static Services start(DatabaseConnection db) {
        return start(db,new SessionManager());
    }

    public static Services start(DatabaseConnection db, SessionManager sessions) {
        var clock = Clock.systemDefaultZone();
        var auth = new AuthService(new UserDAO(db), sessions);
        var enrollment = new EnrollmentService(new CourseLockRegistry(), new EnrollmentQueueManager(),
                new EnrollmentDAO(), new JdbcTransactionRunner(db), clock);
        var courses = new CourseService(new CourseDAO(db), clock, enrollment, Set.of(CourseService.Editor.ADMIN));
        for (var course : courses.listCourses()) enrollment.restoreCourseState(course.id());
        return new Services(auth, courses, enrollment, new PortalQueries(db), new AccountService(db,sessions));
    }
}
