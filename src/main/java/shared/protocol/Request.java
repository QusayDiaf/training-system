package shared.protocol;

import shared.dto.CourseDTO;
import shared.dto.StudentRegistration;
import java.io.Serializable;
import java.util.Set;

public record Request(Action action, String email, String password, Long courseId,
                      Long targetStudentId, Double score, CourseDTO course,
                      Long[] prerequisiteIds, StudentRegistration registration,
                      RoleChange roles) implements Serializable {
    private static final long serialVersionUID = 3L;

    public Request(Action action, String email, String password, Long courseId) {
        this(action, email, password, courseId, null, null, null, null, null, null);
    }

    public static Request register(StudentRegistration student, char[] password) {
        return new Request(Action.REGISTER_STUDENT, null, new String(password), null,
                null, null, null, null, student, null);
    }

    public static Request createAccount(StudentRegistration data, char[] password, boolean trainer) {
        return new Request(trainer ? Action.CREATE_TRAINER : Action.CREATE_STUDENT, null, new String(password),
                null, null, null, null, null, data, null);
    }

    public static Request changeRoles(RoleChange roles) {
        return new Request(Action.CHANGE_ROLES, null, null, null, null, null, null, null, null, roles);
    }

    public static Request forCourse(Action action, Long id) {
        return new Request(action, null, null, id);
    }

    public static Request staff(Action action, long id, long target, Double score) {
        return new Request(action, null, null, id, target, score, null, null, null, null);
    }

    public static Request save(CourseDTO course, Set<Long> prerequisites) {
        return new Request(Action.SAVE_COURSE, null, null, null, null, null, course,
                prerequisites.toArray(Long[]::new), null, null);
    }

    public Action getAction() { return action; }
    public String getEmail() { return email; }
    public String getPassword() { return password; }
    public Long getCourseId() { return courseId; }
    @Override public String toString() { return "Request[" + action + "]"; }
}
