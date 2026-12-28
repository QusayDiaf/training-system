package shared.protocol;

import shared.dto.CourseDTO;
import java.io.Serializable;

/** targetStudentId is only for staff actions. The actor always comes from the socket session. */
public record Request(Action action, String email, String password, Long courseId,
                      Long targetStudentId, Double score, CourseDTO course,
                      Long prerequisiteId) implements Serializable {
    private static final long serialVersionUID = 2L;

    public Request(Action action, String email, String password, Long courseId) {
        this(action, email, password, courseId, null, null, null, null);
    }

    public static Request forCourse(Action action, Long id) {
        return new Request(action, null, null, id);
    }

    public static Request staff(Action action, long id, long target, Double score) {
        return new Request(action, null, null, id, target, score, null, null);
    }

    public static Request save(CourseDTO course, Long prerequisite) {
        return new Request(Action.SAVE_COURSE, null, null, null, null, null, course, prerequisite);
    }

    public Action getAction() { return action; }
    public String getEmail() { return email; }
    public String getPassword() { return password; }
    public Long getCourseId() { return courseId; }
    @Override public String toString() { return "Request[" + action + "]"; }
}
