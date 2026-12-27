package client.network;

import client.controller.AppException;
import client.controller.TrainingGateway;
import shared.dto.*;
import shared.protocol.*;
import java.io.*;
import java.net.*;
import java.time.LocalDateTime;
import java.util.*;
import static shared.protocol.Action.*;

/** SwingWorker calls these methods. One login owns one connection until logout or failure. */
public final class ServerConnection implements TrainingGateway, AutoCloseable {
    private final int port;
    private final java.util.function.ToIntFunction<List<Account>> choose;
    private Socket socket;
    private List<Account> profiles = List.of();

    public ServerConnection() { this(5000); }
    public ServerConnection(int port) { this(port, roles -> 0); }
    public ServerConnection(int port, java.util.function.ToIntFunction<List<Account>> choose) {
        this.port = port;
        this.choose = choose;
    }

    public synchronized void connect() throws IOException {
        close();
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 5000);
            socket.setSoTimeout(15000);
        } catch (IOException failure) {
            close();
            throw failure;
        }
    }

    public synchronized Response sendRequest(Request request) throws IOException {
        if (socket == null) throw new EOFException("Disconnected");
        try {
            Wire.write(socket.getOutputStream(), request);
            return Wire.read(socket.getInputStream(), Response.class);
        } catch (IOException | RuntimeException failure) {
            close();
            throw failure;
        }
    }

    private synchronized Serializable call(Request request) throws AppException {
        boolean login = request.action() == LOGIN;
        Response reply;
        try {
            reply = sendRequest(request);
        } catch (IOException failure) {
            throw new AppException("انقطع الاتصال",
                    "سجّل الدخول وتحقق من النتيجة قبل تكرار آخر طلب.", true);
        }
        if (reply.isSuccess()) return reply.getData();
        if (login) throw new AppException("تعذر الدخول", reply.getMessage());
        boolean expired = reply.isSessionExpired();
        if (expired) close();
        throw new AppException(expired ? "انتهت الجلسة" : "تعذر تنفيذ الطلب", reply.getMessage(), expired);
    }

    private static List<Account> accounts(AccountDTO dto) {
        var user = dto.user();
        var roles = new ArrayList<Account>();
        if (dto.admin()) roles.add(new Account(user.id(), user.fullName(), user.email(), Role.ADMIN));
        if (dto.instructorId() != null)
            roles.add(new Account(dto.instructorId(), user.fullName(), user.email(), Role.TRAINER));
        if (dto.studentId() != null)
            roles.add(new Account(dto.studentId(), user.fullName(), user.email(), Role.STUDENT));
        return List.copyOf(roles);
    }

    @Override public synchronized Account login(String email, String password) throws Exception {
        connect();
        try {
            profiles = accounts((AccountDTO) call(new Request(LOGIN,email,password,null)));
            int index = profiles.size() == 1 ? 0 : choose.applyAsInt(profiles);
            if (index < 0) throw new AppException("الدخول", "تم إلغاء اختيار الصفة.");
            return profiles.get(index);
        } catch (Exception failure) {
            close();
            throw failure;
        }
    }

    public synchronized List<Account> profiles() { return profiles; }

    @Override public synchronized void logout() throws Exception {
        try {
            if (socket != null) call(Request.forCourse(LOGOUT,null));
        } finally { close(); }
    }

    @Override public synchronized void close() {
        profiles = List.of();
        if (socket != null) {
            try { socket.close(); } catch (IOException ignored) { /* connection discarded */ }
            socket = null;
        }
    }

    @Override public List<CourseDTO> courses() throws AppException {
        return List.of((CourseDTO[]) call(Request.forCourse(GET_COURSES,null)));
    }
    @Override public List<Long> prerequisites(long course) throws AppException {
        return List.of((Long[]) call(Request.forCourse(GET_PREREQUISITES,course)));
    }
    @Override public List<EnrollmentDTO> myEnrollments() throws AppException {
        return List.of((EnrollmentDTO[]) call(Request.forCourse(GET_MY_ENROLLMENTS,null)));
    }
    @Override public int waitlistPosition(long course) throws AppException {
        return (Integer) call(Request.forCourse(GET_WAITLIST_POSITION,course));
    }
    @Override public String enroll(long course) throws AppException {
        return (String) call(Request.forCourse(ENROLL,course));
    }
    @Override public void cancel(long course) throws AppException {
        call(Request.forCourse(CANCEL_ENROLLMENT,course));
    }
    @Override public List<EnrollmentDTO> roster(long course) throws AppException {
        return List.of((EnrollmentDTO[]) call(Request.forCourse(GET_ROSTER,course)));
    }
    @Override public void grade(long course, long student, double score) throws AppException {
        call(Request.staff(GRADE,course,student,score));
    }
    @Override public void complete(long course, long student) throws AppException {
        call(Request.staff(COMPLETE,course,student,null));
    }
    @Override public void removeStudent(long course, long student) throws AppException {
        call(Request.staff(REMOVE_STUDENT,course,student,null));
    }
    @Override public void saveCourse(CourseDTO course, Long prerequisite) throws AppException {
        // The existing Swing form submits calendar dates. Preserve times on unchanged days.
        if (course.id() > 0) {
            var old = (CourseDTO) call(Request.forCourse(GET_COURSE_BY_ID,course.id()));
            course = new CourseDTO(course.id(),course.title(),course.courseType(),course.instructorId(),
                    course.instructorName(),course.capacity(),course.availableSeats(),
                    keepTime(course.registrationStart(),old.registrationStart()),
                    keepTime(course.registrationEnd(),old.registrationEnd()),
                    keepTime(course.startDate(),old.startDate()),keepTime(course.endDate(),old.endDate()),
                    course.certificateAccredited(),course.registrationOpen());
        }
        call(Request.save(course,prerequisite));
    }

    private static LocalDateTime keepTime(LocalDateTime value, LocalDateTime old) {
        return value != null && old != null && value.equals(old.toLocalDate().atStartOfDay()) ? old : value;
    }
    @Override public List<Account> users() throws AppException {
        return Arrays.stream((AccountDTO[]) call(Request.forCourse(GET_USERS,null)))
                .flatMap(dto -> accounts(dto).stream()).toList();
    }
    @Override public void changeRole(long id, Role role) throws AppException {
        throw new AppException("للقراءة فقط", "تُدار الصلاحيات خارج تطبيق الشبكة.");
    }
}
