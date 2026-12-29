package server.network;

import server.entity.*;
import server.exception.*;
import server.security.SessionContext;
import shared.dto.*;
import shared.protocol.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Set;

/** One per TCP connection. No client-provided actor or session token. */
final class RequestHandler implements AutoCloseable {
    private final Services services;
    private String sessionId;

    RequestHandler(Services services) { this.services = services; }

    Response handle(Request r) {
        if (r.action() == null) return Response.failure("INVALID_REQUEST", "العملية مطلوبة.");
        try {
            if (r.action() == Action.LOGOUT) {
                close();
                return ok(null);
            }
            if (r.action() == Action.REGISTER_STUDENT) {
                if (sessionId != null) throw new UnauthorizedActionException("Sign out first");
                services.accounts().registerStudent(r.registration(),r.password());
                return ok(null);
            }
            if (r.action() == Action.LOGIN) {
                close();
                var result = services.auth().login(r.email(), r.password());
                var actor = result.session();
                sessionId = actor.sessionId();
                if (!actor.isAdmin() && !actor.isStudent() && !actor.isInstructor()) {
                    close();
                    return Response.failure("UNAUTHORIZED_ACTION", "لا توجد صفة مفعّلة للحساب.");
                }
                return ok(new AccountDTO(result.user(), actor.studentId(), actor.instructorId(), actor.isAdmin()));
            }
            SessionContext actor;
            try {
                actor = services.auth().requireAuthenticated(sessionId);
            } catch (UnauthorizedActionException expired) {
                close();
                return Response.expired();
            }
            return dispatch(r, actor);
        } catch (RuntimeException error) {
            return switch (error) {
                case AccountException e -> Response.failure("ACCOUNT_ERROR",e.getMessage());
                case UnauthorizedActionException e -> Response.failure(e.ERROR_CODE, r.action()==Action.LOGIN
                        ? "البريد أو كلمة المرور غير صحيحة." : "لا تملك صلاحية هذا الإجراء.");
                case ResourceNotFoundException e -> Response.failure(e.ERROR_CODE, "السجل المطلوب غير موجود.");
                case RegistrationClosedException e -> Response.failure(e.ERROR_CODE, "التسجيل مغلق في هذه الدورة.");
                case PrerequisiteMissingException e -> Response.failure(e.ERROR_CODE,
                        "أكمل الدورات المطلوبة أولاً " + e.getMissingCourseIds());
                case TraineeAlreadyEnrolledException e -> Response.failure(e.ERROR_CODE, "سبق التسجيل في هذه الدورة.");
                case CourseCapacityFullException e -> Response.failure(e.ERROR_CODE, "اكتملت المقاعد.");
                case InvalidCourseException e -> Response.failure(e.ERROR_CODE, "راجع السعة والمواعيد والمتطلبات.");
                case DataAccessException e -> Response.failure(e.ERROR_CODE, "تعذّر تأكيد العملية. راجع البيانات قبل تكرارها.");
                case IllegalArgumentException e -> Response.failure("INVALID_REQUEST", "راجع بيانات الطلب والدرجة والمواعيد.");
                case IllegalStateException e -> Response.failure("INVALID_STATE", "حالة التسجيل لا تسمح بهذه العملية.");
                default -> throw error;
            };
        }
    }

    private Response dispatch(Request r, SessionContext actor) {
        var courses = services.courses();
        var enrollments = services.enrollment();
        return switch (r.action()) {
            case GET_CURRENT_USER -> ok(services.auth().getCurrentUser(sessionId));
            case GET_COURSES -> ok(courses.listCourses().toArray(CourseDTO[]::new));
            case GET_COURSE_BY_ID -> ok(courses.getCourseById(id(r.courseId())));
            case GET_PREREQUISITES -> ok(courses.getPrerequisiteCourseIds(id(r.courseId())).toArray(Long[]::new));
            case GET_MY_ENROLLMENTS -> ok(services.portal().mine(actor).toArray(EnrollmentDTO[]::new));
            case GET_WAITLIST_POSITION -> ok(enrollments.getWaitlistPosition(actor, id(r.courseId())).orElse(0));
            case ENROLL -> ok(enrollments.enroll(actor, id(r.courseId())).outcomeType().name());
            case CANCEL_ENROLLMENT -> {
                enrollments.cancelEnrollment(actor, id(r.courseId()));
                yield ok(null); // Never disclose the promoted student to the departing student.
            }
            case GET_ROSTER -> ok(courses.listCourseRoster(actor, id(r.courseId()))
                    .toArray(EnrollmentDTO[]::new));
            case REMOVE_STUDENT -> {
                enrollments.cancelEnrollmentByAdmin(actor, id(r.courseId()), id(r.targetStudentId()));
                yield ok(null);
            }
            case GRADE -> {
                if (r.score() == null || !Double.isFinite(r.score())) throw new IllegalArgumentException();
                enrollments.setGrade(actor, id(r.courseId()), id(r.targetStudentId()), BigDecimal.valueOf(r.score()));
                yield ok(null);
            }
            case COMPLETE -> {
                enrollments.completeCourse(actor, id(r.courseId()), id(r.targetStudentId()));
                yield ok(null);
            }
            case CREATE_STUDENT, CREATE_TRAINER -> {
                services.accounts().createAccount(actor,r.registration(),r.password(),r.action() == Action.CREATE_TRAINER);
                yield ok(null);
            }
            case CHANGE_ROLES -> {
                services.accounts().changeRoles(actor,r.roles());
                yield ok(null);
            }
            case GET_USERS -> ok(services.accounts().directory(actor).toArray(AccountDTO[]::new));
            case SAVE_COURSE -> {
                TrainingCourse draft = course(r.course());
                if (r.prerequisiteIds() == null) throw new IllegalArgumentException();
                Set<Long> required = new java.util.LinkedHashSet<>();
                for (Long prerequisite : r.prerequisiteIds()) required.add(id(prerequisite));
                if (draft.getId() == 0) yield ok(courses.createCourse(actor, draft, required));
                courses.updateCourse(actor, draft, required);
                yield ok(draft.getId());
            }
            case LOGIN, LOGOUT, REGISTER_STUDENT -> throw new IllegalStateException();
        };
    }

    private static long id(Long value) {
        if (value == null || value <= 0) throw new IllegalArgumentException();
        return value;
    }

    private static TrainingCourse course(CourseDTO c) {
        if (c == null || c.id() < 0 || c.instructorId() <= 0 || c.courseType() == null ||
                c.registrationStart()==null || c.registrationEnd()==null || c.startDate()==null || c.endDate()==null)
            throw new InvalidCourseException("Missing course fields");
        return switch (c.courseType()) {
            case "TECHNICAL_WORKSHOP" -> new TechnicalWorkshop(c.id(),c.title(),c.instructorId(),c.capacity(),
                    c.registrationStart(),c.registrationEnd(),c.startDate(),c.endDate(),c.certificateAccredited());
            case "CERTIFICATION_COURSE" -> new CertificationCourse(c.id(),c.title(),c.instructorId(),c.capacity(),
                    c.registrationStart(),c.registrationEnd(),c.startDate(),c.endDate(),c.certificateAccredited());
            default -> throw new InvalidCourseException("Unknown type");
        };
    }

    private static Response ok(Serializable data) { return Response.success("تمت العملية", data); }

    @Override public void close() {
        if (sessionId != null) services.auth().logout(sessionId);
        sessionId = null;
    }
}
