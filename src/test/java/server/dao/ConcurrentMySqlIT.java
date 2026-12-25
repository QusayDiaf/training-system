package server.dao;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.database.JdbcHelper;
import server.entity.TechnicalWorkshop;
import server.exception.*;
import server.security.SessionContext;
import server.security.SessionManager;
import server.service.CourseService;
import server.service.EnrollmentService;

import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(25)
class ConcurrentMySqlIT extends MySqlFixture {
    private final SessionManager sessions = new SessionManager();
    private final Clock clock = Clock.fixed(now.toInstant(ZoneOffset.UTC),ZoneOffset.UTC);
    private final EnrollmentQueueManager queue = new EnrollmentQueueManager();

    private SessionContext student(long id) {
        return sessions.createSession(100+id,"u"+id+"@example.org",id,null,false);
    }

    private EnrollmentService independentService() {
        return new EnrollmentService(new CourseLockRegistry(),new EnrollmentQueueManager(),dao,transactions,clock);
    }

    @Test
    void tenIndependentLocksRaceForLastSeat() throws Exception {
        var ready = new CyclicBarrier(10);
        List<Future<EnrollmentService.EnrollmentOutcome>> results = new ArrayList<>();
        int winners = 0;
        Set<Integer> positions = new HashSet<>();
        try (var workers = Executors.newFixedThreadPool(10)) {
            for (int i=1; i<=10; i++) {
                var actor = student(i);
                var service = independentService();
                results.add(workers.submit(() -> {
                    ready.await(5,TimeUnit.SECONDS);
                    return service.enroll(actor,1);
                }));
            }
            for (var f : results) {
                var outcome = f.get(10,TimeUnit.SECONDS);
                if (outcome.enrollment() != null) winners++;
                else positions.add(outcome.waitlistPosition());
            }
        }
        assertEquals(1,winners);
        assertEquals(Set.of(1,2,3,4,5,6,7,8,9),positions);
        assertEquals(1,count("SELECT COUNT(*) FROM enrolled_trainees"));
        assertEquals(9,count("SELECT COUNT(*) FROM waitlist_entries"));
        assertEquals(0,count("SELECT COUNT(*) FROM waitlist_entries JOIN enrolled_trainees USING(course_id,student_id)"));
    }

    @Test
    void concurrentSameStudentAndCancellationVersusNewcomer() throws Exception {
        var first = student(1);
        var waiting = student(2);
        var next = student(3);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var barrier = new CyclicBarrier(2);
            Callable<Boolean> request = () -> {
                barrier.await(5,TimeUnit.SECONDS);
                try {
                    independentService().enroll(first,1);
                    return true;
                } catch (TraineeAlreadyEnrolledException e) {
                    return false;
                }
            };
            var a = workers.submit(request);
            var b = workers.submit(request);
            assertNotEquals(a.get(5,TimeUnit.SECONDS),b.get(5,TimeUnit.SECONDS));
            independentService().enroll(waiting,1);
            var cancel = workers.submit(() -> {
                barrier.await(5,TimeUnit.SECONDS);
                return independentService().cancelEnrollment(first,1);
            });
            var enroll = workers.submit(() -> {
                barrier.await(5,TimeUnit.SECONDS);
                return independentService().enroll(next,1);
            });
            assertEquals(2,cancel.get(5,TimeUnit.SECONDS).promotedEnrollment().studentId());
            assertNotNull(enroll.get(5,TimeUnit.SECONDS).waitlistPosition());
        }
        assertEquals(3,count("SELECT student_id FROM waitlist_entries"));
        assertEquals(2,count("SELECT student_id FROM enrolled_trainees WHERE status='ENROLLED'"));
    }

    @Test
    void oppositeEdgesCannotCommitTogether() throws Exception {
        var admin = sessions.createSession(112,"u12@example.org",null,null,true);
        var start = new CyclicBarrier(2);
        List<Future<Boolean>> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (long id : List.of(1L,2L)) {
                var catalog = new CourseService(courses,clock,independentService(),Set.of(CourseService.Editor.ADMIN));
                var course = new TechnicalWorkshop(id,"x",31,2,now,now.plusDays(1),now.plusDays(2),now.plusDays(3),false);
                results.add(pool.submit(() -> {
                    start.await(5,TimeUnit.SECONDS);
                    try {
                        catalog.updateCourse(admin,course,Set.of(3-id));
                        return true;
                    } catch (InvalidCourseException cycle) {
                        return false;
                    }
                }));
            }
            assertNotEquals(results.getFirst().get(5,TimeUnit.SECONDS),results.getLast().get(5,TimeUnit.SECONDS));
        }
        assertEquals(1,count("SELECT COUNT(*) FROM course_prerequisites"));
    }

    @Test
    void registrationClosesDuringDatabaseLock() throws Exception {
        var current = new AtomicReference<>(clock.instant());
        Clock mutable = new Clock() {
            public ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(ZoneId zone) { return Clock.fixed(instant(),zone); }
            public Instant instant() { return current.get(); }
        };
        var actor = student(2);
        var service = new EnrollmentService(new CourseLockRegistry(),queue,dao,transactions,mutable);
        blockedRequest(service, actor, () -> current.set(clock.instant().plus(Duration.ofDays(1))),
                RegistrationClosedException.class);
    }

    @Test
    void logoutDuringDatabaseLock() throws Exception {
        var actor = student(2);
        blockedRequest(independentService(),actor,() -> sessions.invalidate(actor.sessionId()),
                UnauthorizedActionException.class);
    }

    private void blockedRequest(EnrollmentService service, SessionContext actor, Runnable change,
                                Class<? extends Exception> expected) throws Exception {
        try (var pool = Executors.newSingleThreadExecutor(); var blocker = db.open();
             var statement = blocker.createStatement()) {
            blocker.setAutoCommit(false);
            statement.executeQuery("SELECT id FROM training_courses WHERE id=1 FOR UPDATE").close();
            Future<?> task = pool.submit(() -> service.enroll(actor,1));
            try {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                boolean waiting = false;
                while (!waiting && System.nanoTime() < deadline) {
                    try (var rs = statement.executeQuery("SHOW FULL PROCESSLIST")) {
                        while (rs.next()) {
                            String info = rs.getString("Info");
                            if (blocker.getCatalog().equals(rs.getString("db")) && info != null
                                    && info.startsWith("SELECT * FROM training_courses WHERE id=")
                                    && info.contains("FOR UPDATE")) waiting = true;
                        }
                    }
                    if (!waiting) Thread.sleep(10);
                }
                assertTrue(waiting,"second connection must reach the locking query");
                assertFalse(task.isDone());
                change.run();
            } finally {
                blocker.rollback();
            }
            var failure = assertThrows(ExecutionException.class, () -> task.get(5,TimeUnit.SECONDS));
            assertInstanceOf(expected,failure.getCause());
        }
        assertEquals(0,count("SELECT COUNT(*) FROM enrolled_trainees"));
    }

    @Test
    void databaseFailureAfterInsert() {
        var service = new EnrollmentService(new CourseLockRegistry(),queue,dao,transactions,clock);
        service.restoreCourseState(1);
        sql("CREATE TRIGGER reject_insert AFTER INSERT ON enrolled_trainees FOR EACH ROW " +
                "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='forced insert failure'");
        var error = assertThrows(DataAccessException.class, () -> service.enroll(student(2),1));
        assertEquals("45000",((SQLException)error.getCause()).getSQLState());
        assertEquals(0,count("SELECT COUNT(*) FROM enrolled_trainees"));
        assertEquals(1,queue.getAvailableSeats(1).orElseThrow());
    }

    @Test
    void databaseFailureDuringPromotion() {
        var service = new EnrollmentService(new CourseLockRegistry(),queue,dao,transactions,clock);
        var a = student(2);
        service.enroll(a,1);
        service.enroll(student(3),1);
        var before = queue.snapshot(1);
        sql("CREATE TRIGGER reject_promotion BEFORE DELETE ON waitlist_entries FOR EACH ROW " +
                "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='forced promotion failure'");
        var error = assertThrows(DataAccessException.class, () -> service.cancelEnrollment(a,1));
        assertEquals("45000",((SQLException)error.getCause()).getSQLState());
        assertEquals(2,count("SELECT student_id FROM enrolled_trainees WHERE status='ENROLLED'"));
        assertEquals(1,count("SELECT COUNT(*) FROM enrolled_trainees"));
        assertEquals(3,count("SELECT student_id FROM waitlist_entries"));
        assertEquals(before,queue.snapshot(1));
        assertEquals(0,queue.getAvailableSeats(1).orElseThrow());
    }

    @Test
    void deadlockVictimRollsBackTheWholeTransaction() throws Exception {
        var barrier = new CyclicBarrier(2);
        List<Future<Integer>> results = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int first : List.of(1,2)) {
                results.add(pool.submit(() -> {
                    try {
                        return transactions.executeInTransaction(tx -> {
                            JdbcHelper.update(tx,"SET SESSION innodb_lock_wait_timeout=5");
                            JdbcHelper.update(tx,"UPDATE training_courses SET capacity=2 WHERE id=?",first);
                            try {
                                barrier.await(4,TimeUnit.SECONDS);
                            } catch (Exception e) {
                                throw new AssertionError(e);
                            }
                            dao.findCourseForUpdate(tx,3-first).orElseThrow();
                            return 0;
                        });
                    } catch (DataAccessException e) {
                        return ((SQLException)e.getCause()).getErrorCode();
                    }
                }));
            }
            var codes = List.of(results.getFirst().get(12,TimeUnit.SECONDS),results.getLast().get(12,TimeUnit.SECONDS));
            assertTrue(codes.contains(1213),codes.toString());
            assertTrue(codes.contains(0),codes.toString());
        }
        assertEquals(1,count("SELECT COUNT(*) FROM training_courses WHERE capacity=2"));
        independentService().enroll(student(1),1);
    }
}
