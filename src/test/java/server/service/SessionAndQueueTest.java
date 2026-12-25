package server.service;

import org.junit.jupiter.api.Test;
import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.concurrency.EnrollmentQueueManager.WaitlistTicket;
import server.exception.*;
import server.security.SessionManager;

import java.time.*;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.*;

class SessionAndQueueTest {
    static final class TestClock extends Clock {
        Instant time = Instant.EPOCH;
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return Clock.fixed(time,zone); }
        public Instant instant() { return time; }
    }

    @Test
    void idleAndAbsoluteExpirationAtBoundary() {
        var time = new TestClock();
        var sessions = new SessionManager(time, Duration.ofHours(2), Duration.ofMinutes(30));
        var s = sessions.createSession(1,"a@example.org",null,null,false);
        var idle = sessions.createSession(2,"b@example.org",null,null,false);
        for (int i=1; i<=5; i++) {
            time.time = time.time.plus(Duration.ofMinutes(20));
            assertSame(s,sessions.requireSession(s.sessionId()));
        }
        assertEquals(1,sessions.cleanupExpiredSessions());
        assertTrue(sessions.findSession(idle.sessionId()).isEmpty());
        time.time = time.time.plus(Duration.ofMinutes(20));
        assertThrows(UnauthorizedActionException.class, () -> sessions.requireSession(s.sessionId()));
        var next = sessions.createSession(1,"a@example.org",null,null,false);
        time.time = time.time.plus(Duration.ofMinutes(30));
        assertTrue(sessions.findSession(next.sessionId()).isEmpty());
        assertEquals(0,sessions.activeSessionCount());
        assertFalse(s.toString().contains(s.sessionId()));
    }

    @Test
    void dirtyQueueAndOrdering() {
        var q = new EnrollmentQueueManager();
        var a = new WaitlistTicket(1,1,2,LocalDateTime.MIN);
        var b = new WaitlistTicket(2,1,3,LocalDateTime.MIN);
        assertThrows(IllegalArgumentException.class, () -> q.initializeCourseState(1,0,List.of(b,a)));
        assertThrows(IllegalArgumentException.class, () -> q.initializeCourseState(2,0,List.of(a)));
        q.initializeCourseState(1,0,List.of(a,b));
        q.enqueueIfAbsent(1,3,2,LocalDateTime.MIN);
        assertEquals(2,q.size(1));
        assertEquals(a,q.pollNext(1).orElseThrow());
        q.markDirty(1);
        assertTrue(q.needsReload(1));
        assertTrue(q.positionOf(1,3).isEmpty());
        assertTrue(q.snapshot(1).isEmpty());
        assertTrue(q.getAvailableSeats(1).isEmpty());
    }

    @Test
    void lockReleaseInterruptionAndErrorContracts() {
        var locks = new CourseLockRegistry();
        assertThrows(IllegalStateException.class, () -> locks.runWithLock(1, () -> {
            throw new IllegalStateException();
        }));
        assertFalse(locks.getLock(1).isLocked());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> locks.runWithLock(1, () -> fail()));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        assertEquals("STUDENT_ALREADY_ENROLLED", TraineeAlreadyEnrolledException.ERROR_CODE);
        assertEquals("UNAUTHORIZED_ACTION", UnauthorizedActionException.ERROR_CODE);
        assertEquals("COURSE_CAPACITY_FULL", CourseCapacityFullException.ERROR_CODE);
        assertEquals("REGISTRATION_CLOSED", RegistrationClosedException.ERROR_CODE);
        assertEquals("RESOURCE_NOT_FOUND", ResourceNotFoundException.ERROR_CODE);
        assertEquals("PREREQUISITE_MISSING", PrerequisiteMissingException.ERROR_CODE);
        assertThrows(UnsupportedOperationException.class,
                () -> new PrerequisiteMissingException(2,List.of(1L)).getMissingCourseIds().clear());
    }
}
