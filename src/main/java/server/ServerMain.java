package server;

import server.concurrency.CourseLockRegistry;
import server.concurrency.EnrollmentQueueManager;
import server.dao.CourseDAO;
import server.dao.EnrollmentDAO;
import server.dao.UserDAO;
import server.database.DatabaseConnection;
import server.database.JdbcTransactionRunner;
import server.entity.CertificationCourse;
import server.entity.TechnicalWorkshop;
import server.exception.*;
import server.security.SessionContext;
import server.security.SessionManager;
import server.service.AuthService;
import server.service.CourseService;
import server.service.EnrollmentService;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.UUID;

/** تجربة محلية لخدمات السيرفر على MySQL من دون تشغيل الشبكة. */
public final class ServerMain {
    private final AuthService auth;
    private final EnrollmentService enrollment;
    private final CourseService courses;
    private final DemoData.Accounts accounts;
    private final List<Long> courseIds;
    private int passed;

    public static void main(String[] args) throws IOException, SQLException {
        if (args.length > 1 || (args.length == 1 && !args[0].equals("--manual"))) {
            System.out.println("ServerMain [--manual]   تشغيل تلقائي أو تجربة يدوية");
            return;
        }
        String batch = UUID.randomUUID().toString().substring(0, 12);
        System.out.printf("MySQL | %s | دفعة التجربة %s%n", DemoData.SCHEMA, batch);
        try {
            var demo = new ServerMain(DemoData.prepare(), batch);
            demo.run(args.length == 1);
        } catch (SQLException | DataAccessException failure) {
            System.err.println("تعذّرت عملية MySQL. راجع صلاحيات قاعدة التجربة وإعدادات TRAINING_TEST_DB_USER وTRAINING_TEST_DB_PASSWORD وTRAINING_TEST_DB_PORT.");
            throw failure;
        }
    }

    private ServerMain(DatabaseConnection db, String batch) {
        var transactions = new JdbcTransactionRunner(db);
        var clock = Clock.systemDefaultZone();
        auth = new AuthService(new UserDAO(db), new SessionManager());
        enrollment = new EnrollmentService(new CourseLockRegistry(), new EnrollmentQueueManager(),
                new EnrollmentDAO(), transactions, clock);
        courses = new CourseService(new CourseDAO(db), clock, enrollment, Set.of(CourseService.Editor.ADMIN));
        accounts = DemoData.seedAccounts(transactions, auth, batch);

        var now = LocalDateTime.now(clock).withNano(0);
        var admin = accounts.admin();
        long teacher = accounts.teacher().requireInstructorId();
        String tag = " [" + batch + "]";
        long basics = courses.createCourse(admin, new TechnicalWorkshop(0, "Java Basics" + tag, teacher, 2,
                now.minusDays(1), now.plusDays(3), now.plusDays(4), now.plusDays(6), false), Set.of());
        long advanced = courses.createCourse(admin, new CertificationCourse(0, "Advanced Java" + tag, teacher, 2,
                now.minusDays(1), now.plusDays(8), now.plusDays(9), now.plusDays(12), true), Set.of(basics));
        long jdbc = courses.createCourse(admin, new TechnicalWorkshop(0, "JDBC" + tag, teacher, 1,
                now.minusDays(1), now.plusDays(3), now.plusDays(4), now.plusDays(6), false), Set.of());
        long closed = courses.createCourse(admin, new TechnicalWorkshop(0, "SQL" + tag,
                accounts.otherTeacher().requireInstructorId(), 2, now.minusDays(4), now.minusDays(1),
                now.plusDays(1), now.plusDays(2), false), Set.of());
        courseIds = List.of(basics, advanced, jdbc, closed);
    }

    private void run(boolean manual) {
        try {
            for (int i = 0; i < accounts.students().size(); i++) {
                var student = accounts.students().get(i);
                System.out.printf("طالب %d | %s | student_id=%d%n", i + 1,
                        auth.getCurrentUser(student.sessionId()).fullName(), student.requireStudentId());
            }
            showState();
            if (manual) {
                manualMode();
            } else {
                checkRules();
                showState();
                var salem = accounts.students().getFirst();
                auth.logout(salem.sessionId());
                expect(UnauthorizedActionException.class, "رفض الجلسة بعد الخروج",
                        () -> enrollment.enroll(salem, courseIds.get(2)));
                System.out.printf("%nنجحت جميع الفحوصات (%d). راجع الجداول في %s.%n", passed, DemoData.SCHEMA);
            }
        } finally {
            for (var student : accounts.students()) auth.logout(student.sessionId());
            auth.logout(accounts.admin().sessionId());
            auth.logout(accounts.teacher().sessionId());
            auth.logout(accounts.otherTeacher().sessionId());
        }
    }

    private void checkRules() {
        var salem = accounts.students().get(0);
        var maryam = accounts.students().get(1);
        var ali = accounts.students().get(2);
        var teacher = accounts.teacher();
        long student = salem.requireStudentId();
        long basics = courseIds.get(0);
        long advanced = courseIds.get(1);
        long jdbc = courseIds.get(2);
        long closed = courseIds.get(3);

        System.out.println("\nفحص قواعد الأعمال");
        expect(UnauthorizedActionException.class, "رفض كشف الطلبة لغير المدرّب والمشرف",
                () -> courses.listCourseRoster(salem, basics));
        expect(RegistrationClosedException.class, "رفض التسجيل بعد الإغلاق", () -> enrollment.enroll(ali, closed));
        expect(PrerequisiteMissingException.class, "رفض المتقدم قبل إكمال الأساسيات",
                () -> enrollment.enroll(salem, advanced));
        enrollment.enroll(salem, basics);
        check(courses.getCourseById(basics).availableSeats() == 1, "حفظ التسجيل وخصم مقعد واحد");
        expect(TraineeAlreadyEnrolledException.class, "منع التسجيل المكرر", () -> enrollment.enroll(salem, basics));
        expect(UnauthorizedActionException.class, "منع مدرّب آخر من رصد الدرجة",
                () -> enrollment.setGrade(accounts.otherTeacher(), basics, student, BigDecimal.TEN));
        expect(IllegalArgumentException.class, "رفض درجة أعلى من 100",
                () -> enrollment.setGrade(teacher, basics, student, BigDecimal.valueOf(101)));
        var score = new BigDecimal("89.50");
        enrollment.setGrade(teacher, basics, student, score);
        var completed = enrollment.completeCourse(teacher, basics, student);
        check(completed.status().equals("COMPLETED") && score.equals(completed.finalScore()),
                "إكمال الأساسيات وحفظ الدرجة 89.50");
        check(enrollment.enroll(salem, advanced).enrollment() != null, "قبول الطالب بعد إكمال المتطلب");
        enrollment.enroll(maryam, basics);
        enrollment.setGrade(teacher, basics, maryam.requireStudentId(), BigDecimal.TEN);
        enrollment.cancelEnrollment(maryam, basics);
        check(enrollment.enroll(maryam, basics).enrollment().finalScore() == null,
                "إعادة التسجيل بعد الإلغاء دون الدرجة القديمة");

        enrollment.enroll(salem, jdbc);
        expect(CourseCapacityFullException.class, "رفض التسجيل المباشر بعد امتلاء JDBC",
                () -> enrollment.enrollOrThrowWhenFull(maryam, jdbc));
        var first = enrollment.enroll(maryam, jdbc);
        var second = enrollment.enroll(ali, jdbc);
        check(Integer.valueOf(1).equals(first.waitlistPosition()) && Integer.valueOf(2).equals(second.waitlistPosition()),
                "مريم أولاً في الانتظار ثم علي");
        var cancelled = enrollment.cancelEnrollment(salem, jdbc);
        check(cancelled.promotedEnrollment() != null
                        && cancelled.promotedEnrollment().studentId() == maryam.requireStudentId()
                        && enrollment.getWaitlistPosition(ali, jdbc).orElse(0) == 1
                        && courses.getCourseById(jdbc).availableSeats() == 0,
                "إلغاء سالم وترقية مريم آلياً وبقاء علي أول المنتظرين");
    }

    private void check(boolean success, String label) {
        if (!success) throw new IllegalStateException("[FAIL] " + label);
        System.out.printf("[PASS %02d] %s%n", ++passed, label);
    }

    private void expect(Class<? extends RuntimeException> type, String label, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            if (!type.isInstance(failure)) throw failure;
            check(true, label + " — " + failure.getClass().getSimpleName());
            return;
        }
        throw new IllegalStateException("[FAIL] " + label + " — لم يُرفض الطلب");
    }

    private void showState() {
        System.out.println("\nحالة الدورات من MySQL");
        for (int i = 0; i < courseIds.size(); i++) {
            long id = courseIds.get(i);
            var course = courses.getCourseById(id);
            System.out.printf("%d) %s | course_id=%d | %s | متاح %d/%d%n", i + 1, course.title(), id,
                    course.registrationOpen() ? "مفتوح" : "مغلق", course.availableSeats(), course.capacity());
            for (var row : courses.listCourseRoster(accounts.admin(), id)) {
                System.out.printf("   %s | %s | الدرجة %s%n", row.studentName(), row.status(),
                        row.finalScore() == null ? "—" : row.finalScore());
            }
            for (var student : accounts.students()) {
                var position = enrollment.getWaitlistPosition(student, id);
                if (position.isPresent()) {
                    System.out.printf("   WAITLISTED #%d | %s%n", position.get(),
                            auth.getCurrentUser(student.sessionId()).fullName());
                }
            }
        }
    }

    private void manualMode() {
        System.out.println("""
                اكتب الأمر ثم رقم الطالب ثم رقم الدورة حسب الترتيب أعلاه، وليس معرّفات MySQL.
                enroll 1 1     تسجيل أو انتظار
                grade 1 1 90   رصد درجة بصفة مدرّب الدورة
                finish 1 1     إكمال الدورة
                cancel 1 1     إلغاء التسجيل أو الانسحاب من الانتظار
                list           تحديث النتائج
                exit           خروج
                الدورة 2 تتطلب إكمال الدورة 1. الدورة 3 فيها مقعد واحد. الدورة 4 مغلقة.
                """);
        Scanner input = new Scanner(System.in);
        while (true) {
            System.out.print("demo> ");
            if (!input.hasNextLine()) return;
            String[] parts = input.nextLine().strip().split("\\s+");
            if (parts[0].equals("exit")) return;
            try {
                if (!parts[0].equals("list")) execute(parts);
                showState();
            } catch (NumberFormatException e) {
                System.out.println("أدخل أرقاماً صحيحة للطالب والدورة ودرجة رقمية.");
            } catch (IllegalArgumentException | IllegalStateException | RegistrationClosedException
                     | PrerequisiteMissingException | TraineeAlreadyEnrolledException | ResourceNotFoundException e) {
                System.out.println("رُفض الطلب — " + e.getMessage());
            }
        }
    }

    private void execute(String[] parts) {
        if (parts.length != (parts[0].equals("grade") ? 4 : 3)) {
            throw new IllegalArgumentException("راجع صيغة الأمر. مثال enroll 1 3");
        }
        int studentNumber = Integer.parseInt(parts[1]);
        int courseNumber = Integer.parseInt(parts[2]);
        if (studentNumber < 1 || studentNumber > accounts.students().size()
                || courseNumber < 1 || courseNumber > courseIds.size()) {
            throw new IllegalArgumentException("رقم الطالب أو الدورة خارج نطاق التجربة.");
        }
        SessionContext student = accounts.students().get(studentNumber - 1);
        long courseId = courseIds.get(courseNumber - 1);
        long instructorId = courses.getCourseById(courseId).instructorId();
        var teacher = instructorId == accounts.teacher().requireInstructorId()
                ? accounts.teacher() : accounts.otherTeacher();
        switch (parts[0]) {
            case "enroll" -> enrollment.enroll(student, courseId);
            case "cancel" -> enrollment.cancelEnrollment(student, courseId);
            case "grade" -> enrollment.setGrade(teacher, courseId, student.requireStudentId(), new BigDecimal(parts[3]));
            case "finish" -> enrollment.completeCourse(teacher, courseId, student.requireStudentId());
            default -> throw new IllegalArgumentException("أمر غير معروف.");
        }
    }
}
