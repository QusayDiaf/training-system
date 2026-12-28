package server.network;

import server.dao.*;
import server.database.DatabaseConnection;
import server.entity.Enrollment;
import server.exception.UnauthorizedActionException;
import server.mapper.EnrollmentMapper;
import server.mapper.UserMapper;
import server.security.SessionContext;
import server.service.CourseService;
import shared.dto.*;
import java.util.*;

/** Adapt existing APIs without adding SQL. Scope is course participants, not every system account. */
public final class PortalQueries {
    private final UserDAO users;
    private final CourseDAO catalog;
    private final EnrollmentDAO registrations = new EnrollmentDAO();
    private final CourseService courses;

    PortalQueries(DatabaseConnection db, CourseService courses) {
        users = new UserDAO(db);
        catalog = new CourseDAO(db);
        this.courses = courses;
    }

    List<EnrollmentDTO> mine(SessionContext actor) {
        SessionContext.requireActive(actor);
        long student = actor.requireStudentId();
        List<EnrollmentDTO> rows = new ArrayList<>();
        for (var course : courses.listCourses()) {
            // Lock one course at a time, in the same order as enrollment writers.
            EnrollmentDTO item = catalog.transactions().executeInTransaction(tx -> {
                SessionContext.requireActive(actor);
                catalog.lockCourseForRead(tx, course.id());
                if (!registrations.isStudent(tx,student,actor.userId()))
                    throw new UnauthorizedActionException("Student required");
                var entry = registrations.findEnrollmentForUpdate(tx,course.id(),student);
                if (entry.isPresent() && entry.get().getStatus() != Enrollment.Status.CANCELLED)
                    return EnrollmentMapper.toDTO(entry.get(),course.title(),
                            registrations.findStudentFullName(tx,student).orElseThrow());
                return registrations.findWaitlistEntry(tx,course.id(),student)
                        .map(w -> new EnrollmentDTO(course.id(),course.title(),student,
                                w.studentName(),"WAITLISTED",w.joinedAt(),null)).orElse(null);
            });
            if (item != null) rows.add(item);
        }
        SessionContext.requireActive(actor);
        return rows;
    }

    private void requireAdmin(SessionContext actor) {
        SessionContext.requireActive(actor);
        if (!actor.isAdmin() || !catalog.isAdmin(actor.userId()))
            throw new UnauthorizedActionException("Admin required");
    }

    List<AccountDTO> directory(SessionContext actor) {
        requireAdmin(actor);
        var teachers = new LinkedHashSet<Long>();
        var students = new LinkedHashSet<Long>();
        for (var c : courses.listCourses()) {
            teachers.add(c.instructorId());
            for (var row : courses.listCourseRoster(actor,c.id()))
                if (!"CANCELLED".equals(row.status())) students.add(row.studentId());
        }
        var rows = new ArrayList<AccountDTO>();
        for (long id : teachers) users.findInstructorById(id).ifPresent(i ->
                rows.add(new AccountDTO(UserMapper.toDTO(i.getUser()),null,id,false)));
        for (long id : students) users.findStudentById(id).ifPresent(s ->
                rows.add(new AccountDTO(UserMapper.toDTO(s.getUser()),id,null,false)));
        requireAdmin(actor);
        return rows;
    }
}
