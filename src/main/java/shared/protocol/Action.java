package shared.protocol;

public enum Action {

    // Authentication
    LOGIN,
    LOGOUT,
    GET_CURRENT_USER,

    // Courses
    GET_COURSES,
    GET_COURSE_BY_ID,

    // Enrollment
    ENROLL,
    CANCEL_ENROLLMENT,
    GET_WAITLIST_POSITION

}