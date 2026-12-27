package client.view;

import client.controller.TrainingGateway.*;
import shared.dto.CourseDTO;
import javax.swing.*;
import java.awt.*;
import java.time.*;
import java.util.List;

public class CourseFormView extends Page {
    private final JTextField title = new JTextField(), capacity = new JTextField(), regStart = new JTextField(),
            regEnd = new JTextField(), start = new JTextField(), end = new JTextField();
    private final JComboBox<String> type = new JComboBox<>(new String[]{"دورة بشهادة", "ورشة تقنية"}),
            teacher = new JComboBox<>(), prerequisite = new JComboBox<>();
    private final JCheckBox accredited = new JCheckBox("شهادة معتمدة");
    private List<Account> teachers = List.of();
    private List<CourseDTO> courses = List.of();
    private CourseDTO editing, pending;

    public CourseFormView(Shell app) {
        super(app, "دورة جديدة / تعديل");
        JPanel grid = new JPanel(new GridLayout(0, 2, 12, 8));
        grid.setOpaque(false);
        Object[][] fields = {{"عنوان الدورة", title}, {"النوع", type}, {"المدرّب", teacher}, {"السعة", capacity},
                {"بداية التسجيل (2027-01-05)", regStart}, {"نهاية التسجيل", regEnd}, {"بداية الدورة", start},
                {"نهاية الدورة", end}, {"المتطلب السابق", prerequisite}, {"الاعتماد", accredited}};
        for (Object[] f : fields) {
            grid.add(new JLabel((String) f[0]));
            grid.add((JComponent) f[1]);
        }
        accredited.setOpaque(false);
        add(grid);
        add(Ui.row(Ui.button("حفظ الدورة", true, this::save), Ui.button("رجوع", false, () -> app.go("courses"))),
                BorderLayout.SOUTH);
    }

    /** الدورة المطلوب تعديلها؛ بدونها تفتح الصفحة لدورة جديدة. */
    public void edit(CourseDTO c) { pending = c; }

    private record Data(List<Account> users, List<CourseDTO> courses, List<Long> required) {}

    public void reload() {
        editing = pending;
        pending = null;
        app.run(() -> new Data(app.gateway().users(), app.gateway().courses(),
                editing == null ? List.of() : app.gateway().prerequisites(editing.id())), d -> {
            teachers = d.users().stream().filter(u -> u.role() == Role.TRAINER).toList();
            courses = d.courses();
            teacher.removeAllItems();
            teachers.forEach(u -> teacher.addItem(u.fullName()));
            prerequisite.removeAllItems();
            prerequisite.addItem("لا يوجد");
            courses.forEach(c -> prerequisite.addItem(c.title()));
            CourseDTO c = editing;
            title.setText(c == null ? "" : c.title());
            capacity.setText(c == null ? "" : String.valueOf(c.capacity()));
            regStart.setText(c == null ? "" : c.registrationStart().toLocalDate().toString());
            regEnd.setText(c == null ? "" : c.registrationEnd().toLocalDate().toString());
            start.setText(c == null ? "" : c.startDate().toLocalDate().toString());
            end.setText(c == null ? "" : c.endDate().toLocalDate().toString());
            type.setSelectedIndex(c != null && c.courseType().equals("TECHNICAL_WORKSHOP") ? 1 : 0);
            accredited.setSelected(c != null && c.certificateAccredited());
            for (int i = 0; i < teachers.size(); i++)
                if (c != null && teachers.get(i).id() == c.instructorId()) teacher.setSelectedIndex(i);
            for (int i = 0; i < courses.size(); i++)
                if (d.required().contains(courses.get(i).id())) prerequisite.setSelectedIndex(i + 1);
        });
    }

    private void save() {
        try {
            LocalDateTime a = day(regStart), b = day(regEnd), s = day(start), e = day(end);
            int seats = Integer.parseInt(capacity.getText().trim());
            if (title.getText().isBlank() || seats <= 0 || teacher.getSelectedIndex() < 0
                    || !a.isBefore(b) || b.isAfter(s) || !s.isBefore(e)) throw new IllegalArgumentException();
            Account t = teachers.get(teacher.getSelectedIndex());
            LocalDateTime now = LocalDateTime.now();
            CourseDTO dto = new CourseDTO(editing == null ? 0 : editing.id(), title.getText().trim(),
                    type.getSelectedIndex() == 1 ? "TECHNICAL_WORKSHOP" : "CERTIFICATION_COURSE", t.id(), t.fullName(),
                    seats, seats, a, b, s, e, accredited.isSelected(), now.isAfter(a) && now.isBefore(b));
            int p = prerequisite.getSelectedIndex();
            Long need = p > 0 ? courses.get(p - 1).id() : null;
            app.act(() -> app.gateway().saveCourse(dto, need), () -> app.go("courses"));
        } catch (IllegalArgumentException | DateTimeException ex) {
            Ui.dialog(this, Ui.RED, "بيانات غير صحيحة", "تأكد من العنوان والسعة والمدرّب وترتيب التواريخ.", "حسناً");
        }
    }

    private static LocalDateTime day(JTextField f) { return LocalDate.parse(f.getText().trim()).atStartOfDay(); }
}
