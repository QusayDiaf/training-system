package client.network;

import client.controller.AppException;
import client.controller.TrainingGateway;
import shared.dto.*;
import shared.protocol.*;
import java.io.*;
import java.net.*;
import java.util.*;
import static shared.protocol.Action.*;

/** SwingWorker calls these methods. One login owns one connection until logout or failure. */
public final class ServerConnection implements TrainingGateway, AutoCloseable {
    private final int port;
    private Socket socket;

    public ServerConnection() { this(Endpoint.port()); }
    public ServerConnection(int port) { this.port = port; }

    public synchronized void connect() throws IOException {
        close();
        socket = new Socket();
        try {
            socket.setTcpNoDelay(true);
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
                    "تحقّق من الاتصال ثم راجع نتيجة آخر طلب قبل تكراره.", !login && request.action() != REGISTER_STUDENT);
        }
        if (reply.isSuccess()) return reply.getData();
        if (request.action() == REGISTER_STUDENT) throw new AppException("تعذّر إنشاء الحساب",reply.getMessage());
        if (login) throw new AppException("تعذر الدخول", reply.getMessage());
        boolean expired = reply.isSessionExpired();
        if (expired) close();
        throw new AppException(expired ? "انتهت الجلسة" : "تعذر تنفيذ الطلب", reply.getMessage(), expired);
    }

    private static Account account(AccountDTO dto) {
        var user = dto.user();
        return new Account(user.id(), user.fullName(), user.email(),
                dto.studentId(), dto.instructorId(), dto.admin());
    }

    @Override public synchronized void registerStudent(StudentRegistration student, char[] password) throws Exception {
        connect();
        try {
            call(Request.register(student,password));
        } finally {
            close();
        }
    }

    @Override public void createAccount(StudentRegistration data, char[] password, Role role) throws AppException {
        if (role != Role.STUDENT && role != Role.TRAINER) throw new IllegalArgumentException();
        call(Request.createAccount(data,password,role == Role.TRAINER));
    }

    @Override public synchronized Account login(String email, String password) throws Exception {
        connect();
        try {
            return account((AccountDTO) call(new Request(LOGIN,email,password,null)));
        } catch (Exception failure) {
            close();
            throw failure;
        }
    }

    @Override public synchronized void logout() throws Exception {
        try {
            if (socket != null) call(Request.forCourse(LOGOUT,null));
        } finally { close(); }
    }

    @Override public synchronized void close() {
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
    @Override public void saveCourse(CourseDTO course, Set<Long> prerequisites) throws AppException {
        call(Request.save(course,prerequisites));
    }

    @Override public List<Account> users() throws AppException {
        return Arrays.stream((AccountDTO[]) call(Request.forCourse(GET_USERS,null)))
                .map(ServerConnection::account).toList();
    }

    @Override public void changeRoles(long id, Set<Role> roles) throws AppException {
        call(Request.changeRoles(new RoleChange(id, roles.contains(Role.STUDENT),
                roles.contains(Role.TRAINER), roles.contains(Role.ADMIN))));
    }
}
