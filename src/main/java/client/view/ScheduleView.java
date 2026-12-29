package client.view;

import client.controller.TrainingGateway;
import client.controller.TrainingGateway.*;
import shared.dto.*;
import java.awt.*;
import java.time.*;
import java.util.Comparator;
import java.util.List;

import static client.view.Ui.*;

/** The schema stores date ranges, not individual classroom sessions. */
public class ScheduleView extends Page {
    private final Account me;
    private final Role role;
    private final DataTable table = new DataTable("الدورة","المدرّب","تبدأ","تنتهي","الحالة");

    public ScheduleView(Shell app, Account me, Role role) {
        super(app,"جدول الدورات",switch (role) {
            case STUDENT -> "مواعيد الدورات المسجّل فيها والمكتملة";
            case TRAINER -> "مواعيد الدورات التي تدرّسها";
            case ADMIN -> "جميع الدورات مرتبة حسب تاريخ البداية";
        });
        this.me = me;
        this.role = role;
        refreshButton();
        var box = card(new BorderLayout(),16);
        table.widths(175,125,180,180,85);
        box.add(table);
        add(box);
    }

    record Overview(List<CourseDTO> courses, List<EnrollmentDTO> records,boolean student) {
        List<CourseDTO> schedule() {
            return courses.stream().filter(c -> !student || records.stream().anyMatch(e ->
                    e.courseId() == c.id() && (e.status().equals("ENROLLED") || e.status().equals("COMPLETED"))))
                    .sorted(Comparator.comparing(CourseDTO::startDate)).toList();
        }

        long count(String status) { return records.stream().filter(e -> e.status().equals(status)).count(); }
    }

    static Overview load(TrainingGateway gateway, Account me, Role role) throws Exception {
        var courses = gateway.courses().stream()
                .filter(c -> role != Role.TRAINER || c.instructorId() == me.instructorId()).toList();
        return new Overview(courses,role == Role.STUDENT ? gateway.myEnrollments() : List.of(),role == Role.STUDENT);
    }

    public void reload() {
        app.run(() -> load(app.gateway(),me,role),data -> {
            var now = LocalDateTime.now();
            table.fill(data.schedule().stream().map(c -> new Object[]{c.title(),c.instructorName(),
                    Labels.SHORT.format(c.startDate()),Labels.SHORT.format(c.endDate()),
                    now.isBefore(c.startDate()) ? "قادمة" : now.isBefore(c.endDate()) ? "جارية" : "انتهت"}).toList(),
                    "لا توجد دورات في الجدول بعد");
        });
    }
}
