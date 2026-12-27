package shared.protocol;

import java.io.Serializable;

public class Request implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Action action;
    private final String email;
    private final String password;
    private final Long courseId;

    // Constructor
    public Request(Action action, String email,
                   String password, Long courseId) {

        this.action = action;
        this.email = email;
        this.password = password;
        this.courseId = courseId;
    }

    // Getters
    public Action getAction() {
        return action;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public Long getCourseId() {
        return courseId;
    }
}