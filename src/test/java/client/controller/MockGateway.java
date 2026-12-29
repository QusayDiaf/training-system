package client.controller;

import at.favre.lib.crypto.bcrypt.BCrypt;
import shared.dto.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static client.controller.TrainingGateway.Role.*;

/** Single-client demo. Never opens a database or a network connection. */
public class MockGateway implements TrainingGateway {
    private final Map<Long, String> passwordHashes = new HashMap<>();
    private final Map<Long, Account> users = new LinkedHashMap<>();
    private final Map<Long, CourseDTO> courses = new LinkedHashMap<>();
    private final Map<Long, Set<Long>> required = new HashMap<>();
    // Insertion order is the ticket order for waiting students.
    private final List<EnrollmentDTO> rows = new ArrayList<>();
    private Account me;

    public MockGateway() {
        add(1, "سالم محمد عمر", "student", Set.of(STUDENT));
        add(2, "مريم أحمد علي", "trainer", Set.of(TRAINER));
        add(3, "هدى يوسف إبراهيم", "admin", Set.of(ADMIN));
        add(4, "علي خالد سالم", "ali", Set.of(STUDENT));
        add(5, "نور عبد الله", "noor", Set.of(STUDENT, TRAINER));
        add(6, "آدم يوسف", "adam", Set.of(STUDENT));
        add(7, "سارة ناصر", "sara", Set.of(STUDENT));
        course(1, "أساسيات Java", 2, 20, 7, false);
        course(2, "Java المتقدمة", 2, 15, 28, false);
        course(3, "ورشة JDBC", 2, 1, 12, true);
        course(4, "أساسيات SQL", 5, 25, -24, false);
        course(5, "تصميم الواجهات", 5, 12, 4, true);
        course(6, "هياكل البيانات", 2, 18, 18, false);
        required.put(2L, Set.of(1L));
        rows.add(row(3, 104, "ENROLLED", null));
        rows.add(row(1, 104, "ENROLLED", null));
        rows.add(row(1, 106, "ENROLLED", new BigDecimal("88.25")));
        rows.add(row(1, 107, "ENROLLED", null));
        rows.add(row(5, 101, "ENROLLED", null));
        rows.add(row(4, 101, "COMPLETED", new BigDecimal("94.50")));
    }

    private void add(long id, String name, String mail, Set<Role> roles) {
        users.put(id, new Account(id, name, mail + "@test.ly", roles.contains(STUDENT) ? 100 + id : null,
                roles.contains(TRAINER) ? 200 + id : null, roles.contains(ADMIN)));
    }

    private void course(long id, String title, long teacher, int capacity, int days, boolean workshop) {
        var start = LocalDateTime.now().toLocalDate().plusDays(days).atTime(9, 0);
        courses.put(id, new CourseDTO(id, title, workshop ? "TECHNICAL_WORKSHOP" : "CERTIFICATION_COURSE",
                users.get(teacher).instructorId(), users.get(teacher).fullName(), capacity, capacity,
                start.minusDays(32), start.minusDays(1), start, start.plusDays(workshop ? 2 : 15).plusHours(5),
                !workshop, days > 1));
    }

    private EnrollmentDTO row(long course, long student, String status, BigDecimal score) {
        var c = courses.get(course);
        String name = users.values().stream().filter(u -> Objects.equals(u.studentId(), student))
                .findFirst().orElseThrow().fullName();
        var now = LocalDateTime.now().withNano(0);
        return new EnrollmentDTO(course, c.title(), student, name, status,
                now.isBefore(c.registrationEnd()) ? now : c.registrationEnd().minusDays(1), score);
    }

    private Optional<Account> byEmail(String email) {
        return users.values().stream().filter(u -> u.email().equalsIgnoreCase(email.strip())).findFirst();
    }

    public void registerStudent(StudentRegistration data, char[] password) throws AppException {
        saveAccount(data,password,STUDENT);
    }

    public void createAccount(StudentRegistration data, char[] password, Role role) throws AppException {
        require(ADMIN);
        if (role != STUDENT && role != TRAINER) throw denied();
        saveAccount(data,password,role);
    }

    private void saveAccount(StudentRegistration data, char[] password, Role role) throws AppException {
        try { data.validate(password); }
        catch (IllegalArgumentException e) { throw new AppException("بيانات الحساب", e.getMessage()); }
        if (byEmail(data.email()).isPresent())
            throw new AppException("البريد مستخدم","يوجد حساب بهذا البريد. سجّل الدخول أو استخدم بريداً آخر.");
        long id = Collections.max(users.keySet()) + 1;
        var hash = BCrypt.withDefaults().hashToString(10,password);
        passwordHashes.put(id,hash);
        users.put(id,new Account(id,data.firstName() + " " + data.lastName(),data.email(),role == STUDENT ? 100 + id : null,role == TRAINER ? 200 + id : null,false));
    }

    public Account login(String email, String password) throws AppException {
        me = null;
        var account = byEmail(email).orElse(null);
        if (account != null && password != null) {
            String hash = passwordHashes.get(account.id());
            // Only the original sample accounts use the shared demo password.
            if (hash == null ? "1234".equals(password) : matches(password,hash)) me = account;
        }
        if (me == null) throw new AppException("تعذّر الدخول", "البريد أو كلمة المرور غير صحيحة.");
        return me;
    }

    private static boolean matches(String password,String hash) {
        char[] secret = password.toCharArray();
        try {
            return BCrypt.verifyer().verify(secret,hash).verified;
        } catch (IllegalArgumentException invalid) {
            return false;
        } finally {
            Arrays.fill(secret,'\0');
        }
    }

    public void logout() { me = null; }

    private void require(Role role) throws AppException {
        if (me == null) throw new AppException("انتهت الجلسة", "سجّل الدخول من جديد.", true);
        if (role != null && !me.roles().contains(role)) throw denied();
    }

    private AppException denied() { return new AppException("صلاحية غير متاحة", "لا يمكنك تنفيذ هذا الإجراء."); }

    private int taken(long id) {
        return (int) rows.stream().filter(r -> r.courseId() == id && r.status().equals("ENROLLED")).count();
    }

    private boolean open(CourseDTO c) {
        var now = LocalDateTime.now();
        return !now.isBefore(c.registrationStart()) && now.isBefore(c.registrationEnd());
    }

    public List<CourseDTO> courses() throws AppException {
        require(null);
        return courses.values().stream().map(c -> new CourseDTO(c.id(), c.title(), c.courseType(),
                c.instructorId(), c.instructorName(), c.capacity(), c.capacity() - taken(c.id()),
                c.registrationStart(), c.registrationEnd(), c.startDate(), c.endDate(), c.certificateAccredited(),
                open(c))).toList();
    }

    public List<Long> prerequisites(long id) throws AppException {
        require(null);
        return required.getOrDefault(id, Set.of()).stream().sorted().toList();
    }

    public List<EnrollmentDTO> myEnrollments() throws AppException {
        require(STUDENT);
        return rows.stream().filter(r -> r.studentId() == me.studentId()).toList();
    }

    public List<EnrollmentDTO> roster(long id) throws AppException {
        require(null);
        if (!me.admin() && !Objects.equals(me.instructorId(), courses.get(id).instructorId())) throw denied();
        return rows.stream().filter(r -> r.courseId() == id).toList();
    }

    public int waitlistPosition(long id) throws AppException {
        require(STUDENT);
        var waiting = rows.stream().filter(r -> r.courseId() == id && r.status().equals("WAITLISTED"))
                .map(EnrollmentDTO::studentId).toList();
        return waiting.indexOf(me.studentId()) + 1;
    }

    private EnrollmentDTO find(long id, long student) {
        return rows.stream().filter(r -> r.courseId() == id && r.studentId() == student).findFirst().orElse(null);
    }

    private List<Long> missing(long id, long student) {
        return required.getOrDefault(id, Set.of()).stream().filter(need -> {
            var old = find(need, student);
            return old == null || !old.status().equals("COMPLETED");
        }).toList();
    }

    public String enroll(long id) throws AppException {
        require(STUDENT);
        var c = courses.get(id);
        if (!open(c)) throw new AppException("التسجيل مغلق", "التسجيل خارج الفترة المحددة للدورة.");
        long student = me.studentId();
        var old = find(id, student);
        if (old != null && !old.status().equals("CANCELLED")) {
            if (old.status().equals("WAITLISTED")) return old.status();
            throw new AppException("تسجيل سابق", "لديك تسجيل في هذه الدورة.");
        }
        var needs = missing(id, student);
        if (!needs.isEmpty()) throw new AppException("متطلب ناقص", "أكمل " + courses.get(needs.getFirst()).title() + " أولاً.");
        promote(id);
        String status = taken(id) < c.capacity() ? "ENROLLED" : "WAITLISTED";
        rows.remove(old);
        rows.add(row(id, student, status, null));
        return status;
    }

    private void promote(long id) {
        int free = courses.get(id).capacity() - taken(id);
        for (int i = 0; free > 0 && i < rows.size(); i++) {
            var r = rows.get(i);
            if (r.courseId() == id && r.status().equals("WAITLISTED") && missing(id, r.studentId()).isEmpty()) {
                rows.set(i, row(id, r.studentId(), "ENROLLED", null));
                free--;
            }
        }
    }

    public void cancel(long id) throws AppException {
        require(STUDENT);
        cancel(id, me.studentId());
    }

    public void removeStudent(long id, long student) throws AppException {
        require(ADMIN);
        cancel(id, student);
    }

    private void cancel(long id, long student) throws AppException {
        var r = find(id, student);
        if (r == null) throw denied();
        switch (r.status()) {
            case "WAITLISTED" -> rows.remove(r);
            case "ENROLLED" -> {
                replace(r, "CANCELLED", r.finalScore());
                promote(id);
            }
            default -> throw denied();
        }
    }

    private void replace(EnrollmentDTO r, String status, BigDecimal score) {
        rows.set(rows.indexOf(r), new EnrollmentDTO(r.courseId(), courses.get(r.courseId()).title(),
                r.studentId(), r.studentName(), status, r.enrolledAt(), score));
    }

    private EnrollmentDTO assess(long id, long student) throws AppException {
        require(TRAINER);
        var r = find(id, student);
        if (me.instructorId() != courses.get(id).instructorId() || Objects.equals(me.studentId(), student)
                || r == null || !Set.of("ENROLLED", "COMPLETED").contains(r.status())) throw denied();
        return r;
    }

    public void grade(long id, long student, double score) throws AppException {
        var r = assess(id, student);
        if (!Double.isFinite(score) || score < 0 || score > 100 || BigDecimal.valueOf(score).scale() > 2)
            throw new AppException("درجة غير صحيحة", "أدخل درجة من 0 إلى 100 بمنزلتين عشريتين كحد أقصى.");
        replace(r, r.status(), BigDecimal.valueOf(score));
    }

    public void complete(long id, long student) throws AppException {
        var r = assess(id, student);
        if (!r.status().equals("ENROLLED")) throw denied();
        replace(r, "COMPLETED", r.finalScore());
        if (open(courses.get(id))) promote(id);
    }

    public void saveCourse(CourseDTO c, Set<Long> needs) throws AppException {
        require(ADMIN);
        long id = c.id() == 0 ? Collections.max(courses.keySet()) + 1 : c.id();
        if (c.capacity() < taken(id)) throw new AppException("سعة غير كافية", "عدد المسجلين حالياً " + taken(id));
        var pending = new ArrayDeque<>(needs);
        var seen = new HashSet<Long>();
        while (!pending.isEmpty()) {
            long next = pending.remove();
            if (next == id || !courses.containsKey(next))
                throw new AppException("متطلبات غير صالحة", "تحقق من عدم وجود دورة تعتمد على نفسها.");
            if (seen.add(next)) pending.addAll(prerequisites(next));
        }
        courses.put(id, new CourseDTO(id, c.title(), c.courseType(), c.instructorId(), c.instructorName(), c.capacity(),
                c.capacity(), c.registrationStart(), c.registrationEnd(), c.startDate(), c.endDate(),
                c.certificateAccredited(), open(c)));
        required.put(id, Set.copyOf(needs));
        for (var r : List.copyOf(rows)) if (r.courseId() == id) replace(r, r.status(), r.finalScore());
        if (open(c)) promote(id);
    }

    public List<Account> users() throws AppException {
        require(ADMIN);
        return List.copyOf(users.values());
    }

    public void changeRoles(long id, Set<Role> roles) throws AppException {
        require(ADMIN);
        if (id == me.id() || roles.isEmpty()) throw denied();
        var old = users.get(id);
        if ((!roles.contains(TRAINER) && courses.values().stream().anyMatch(c -> Objects.equals(old.instructorId(), c.instructorId())))
                || (!roles.contains(STUDENT) && rows.stream().anyMatch(r -> Objects.equals(old.studentId(), r.studentId()))))
            throw new AppException("ملف مرتبط", "لا يمكن إزالة صفة مرتبطة بدورات أو تسجيلات سابقة.");
        users.put(id, new Account(id, old.fullName(), old.email(), roles.contains(STUDENT) ? 100 + id : null,
                roles.contains(TRAINER) ? 200 + id : null, roles.contains(ADMIN)));
    }
}
