package client.controller;

import shared.dto.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/** بيانات تجريبية في الذاكرة. كلمة المرور لكل الحسابات 1234. */
public class MockGateway implements TrainingGateway {
    private final Map<Long, Account> users = new LinkedHashMap<>();
    private final Map<Long, CourseDTO> courses = new LinkedHashMap<>();
    private final Map<Long, Long> required = new HashMap<>();
    private final List<EnrollmentDTO> rows = new ArrayList<>();
    private Account me;

    public MockGateway() {
        add(1, "سالم محمد عمر", "student@test.ly", Role.STUDENT);
        add(2, "مريم أحمد علي", "trainer@test.ly", Role.TRAINER);
        add(3, "هدى يوسف إبراهيم", "admin@test.ly", Role.ADMIN);
        add(4, "علي خالد سالم", "ali@test.ly", Role.STUDENT);
        course(1, "أساسيات Java", 20, true);
        course(2, "Java المتقدمة", 15, true);
        course(3, "ورشة JDBC", 1, true);
        course(4, "أساسيات SQL", 25, false);
        required.put(2L, 1L);
        rows.add(row(3, 4, "ENROLLED", null));
        rows.add(row(1, 4, "ENROLLED", null));
    }

    private void add(long id, String name, String email, Role role) { users.put(id, new Account(id, name, email, role)); }

    private void course(long id, String title, int capacity, boolean open) {
        LocalDateTime now = LocalDateTime.now();
        courses.put(id, new CourseDTO(id, title, id == 3 ? "TECHNICAL_WORKSHOP" : "CERTIFICATION_COURSE", 2,
                "مريم أحمد علي", capacity, capacity, now.minusDays(5), now.plusDays(open ? 10 : -1),
                now.plusDays(15), now.plusDays(45), id != 3, open));
    }

    private EnrollmentDTO row(long course, long student, String status, BigDecimal score) {
        return new EnrollmentDTO(course, courses.get(course).title(), student, users.get(student).fullName(),
                status, LocalDateTime.now(), score);
    }

    public Account login(String email, String password) throws AppException {
        me = users.values().stream().filter(u -> u.email().equalsIgnoreCase(email)).findFirst().orElse(null);
        if (me == null || !password.equals("1234")) throw new AppException("تعذر الدخول", "البريد أو كلمة المرور غير صحيحة.");
        return me;
    }

    public void logout() { me = null; }

    public synchronized List<CourseDTO> courses() {
        return courses.values().stream().map(c -> {
            long taken = rows.stream().filter(r -> r.courseId() == c.id() && r.status().equals("ENROLLED")).count();
            return new CourseDTO(c.id(), c.title(), c.courseType(), c.instructorId(), c.instructorName(), c.capacity(),
                    c.capacity() - (int) taken, c.registrationStart(), c.registrationEnd(), c.startDate(), c.endDate(),
                    c.certificateAccredited(), c.registrationOpen());
        }).toList();
    }

    public List<Long> prerequisites(long id) { return required.containsKey(id) ? List.of(required.get(id)) : List.of(); }

    public List<EnrollmentDTO> myEnrollments() { return rows.stream().filter(r -> r.studentId() == me.id()).toList(); }

    public List<EnrollmentDTO> roster(long courseId) { return rows.stream().filter(r -> r.courseId() == courseId).toList(); }

    public int waitlistPosition(long courseId) {
        List<Long> waiting = roster(courseId).stream().filter(r -> r.status().equals("WAITLISTED"))
                .map(EnrollmentDTO::studentId).toList();
        return waiting.indexOf(me.id()) + 1;
    }

    public synchronized String enroll(long courseId) throws AppException {
        CourseDTO c = courses().stream().filter(x -> x.id() == courseId).findFirst().orElseThrow();
        if (!c.registrationOpen()) throw new AppException("التسجيل مغلق", "انتهت فترة التسجيل في هذه الدورة.");
        if (myEnrollments().stream().anyMatch(r -> r.courseId() == courseId))
            throw new AppException("تنبيه", "أنت مسجل أو منتظر في هذه الدورة.");
        for (long need : prerequisites(courseId))
            if (myEnrollments().stream().noneMatch(r -> r.courseId() == need && r.status().equals("COMPLETED")))
                throw new AppException("متطلب ناقص", "يجب إكمال " + courses.get(need).title() + " أولاً.");
        String status = c.availableSeats() > 0 ? "ENROLLED" : "WAITLISTED";
        rows.add(row(courseId, me.id(), status, null));
        return status;
    }

    public synchronized void cancel(long courseId) { removeStudent(courseId, me.id()); }

    public synchronized void removeStudent(long courseId, long studentId) {
        boolean freed = rows.removeIf(r -> r.courseId() == courseId && r.studentId() == studentId && r.status().equals("ENROLLED"));
        rows.removeIf(r -> r.courseId() == courseId && r.studentId() == studentId);
        if (freed) rows.stream().filter(r -> r.courseId() == courseId && r.status().equals("WAITLISTED")).findFirst()
                .ifPresent(r -> replace(courseId, r.studentId(), "ENROLLED", null));
    }

    private void replace(long course, long student, String status, BigDecimal score) {
        rows.replaceAll(r -> r.courseId() == course && r.studentId() == student ? row(course, student, status, score) : r);
    }

    private EnrollmentDTO find(long course, long student) {
        return roster(course).stream().filter(r -> r.studentId() == student).findFirst().orElseThrow();
    }

    public void grade(long course, long student, double score) throws AppException {
        EnrollmentDTO r = find(course, student);
        if (r.status().equals("WAITLISTED")) throw new AppException("تنبيه", "لا تُرصد درجة لطالب في الانتظار.");
        replace(course, student, r.status(), BigDecimal.valueOf(score));
    }

    public void complete(long course, long student) throws AppException {
        EnrollmentDTO r = find(course, student);
        if (!r.status().equals("ENROLLED")) throw new AppException("تنبيه", "الإكمال للطالب المسجل فقط.");
        replace(course, student, "COMPLETED", r.finalScore());
    }

    public void saveCourse(CourseDTO c, Long prerequisite) {
        long id = c.id() != 0 ? c.id() : courses.keySet().stream().mapToLong(Long::longValue).max().orElse(0) + 1;
        courses.put(id, new CourseDTO(id, c.title(), c.courseType(), c.instructorId(), c.instructorName(), c.capacity(),
                c.capacity(), c.registrationStart(), c.registrationEnd(), c.startDate(), c.endDate(),
                c.certificateAccredited(), c.registrationOpen()));
        if (prerequisite == null || prerequisite == id) required.remove(id);
        else required.put(id, prerequisite);
    }

    public List<Account> users() { return List.copyOf(users.values()); }

    public void changeRole(long id, Role role) throws AppException {
        if (id == me.id()) throw new AppException("تنبيه", "لا يمكنك تغيير دورك بنفسك.");
        add(id, users.get(id).fullName(), users.get(id).email(), role);
    }
}
