package client.view;

import shared.dto.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/** طلاب دورة: المدرّب يرصد ويكمل، والأدمن يلغي التسجيل. */
public class RosterView extends Page {
    private final JComboBox<String> course = new JComboBox<>();
    private final DefaultTableModel model = Ui.model("الطالب", "الحالة", "الدرجة");
    private final JTable table = Ui.table(model);
    private final long teacherId; // 0 = الأدمن يرى كل الدورات
    private List<CourseDTO> courses = List.of();
    private List<EnrollmentDTO> students = List.of();
    private boolean loading;

    public RosterView(Shell app, long teacherId) {
        super(app, teacherId == 0 ? "الطلاب المسجلون" : "الطلاب والدرجات");
        this.teacherId = teacherId;
        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(course, BorderLayout.NORTH);
        center.add(new JScrollPane(table));
        add(center);
        course.addActionListener(e -> { if (!loading) load(); });
        if (teacherId == 0) {
            add(Ui.row(Ui.button("ألغِ تسجيل الطالب", true, this::remove)), BorderLayout.SOUTH);
        } else {
            JTextField score = new JTextField(6);
            add(Ui.row(new JLabel("الدرجة"), score, Ui.button("احفظ الدرجة", true, () -> grade(score.getText())),
                    Ui.button("أكمل الدورة", false, this::complete)), BorderLayout.SOUTH);
        }
    }

    public void reload() {
        app.run(() -> app.gateway().courses(), list -> {
            int keep = Math.max(course.getSelectedIndex(), 0);
            courses = list.stream().filter(c -> teacherId == 0 || c.instructorId() == teacherId).toList();
            loading = true;
            course.removeAllItems();
            courses.forEach(c -> course.addItem(c.title()));
            if (!courses.isEmpty()) course.setSelectedIndex(Math.min(keep, courses.size() - 1));
            loading = false;
            load();
        });
    }

    private long courseId() { return courses.get(course.getSelectedIndex()).id(); }

    private void load() {
        model.setRowCount(0);
        students = List.of();
        if (course.getSelectedIndex() < 0) return;
        long id = courseId();
        app.run(() -> app.gateway().roster(id), list -> {
            students = list;
            model.setRowCount(0);
            for (EnrollmentDTO e : list) model.addRow(new Object[]{e.studentName(), Labels.status(e.status()),
                    e.finalScore() == null ? "-" : e.finalScore()});
        });
    }

    private EnrollmentDTO selected() {
        int row = table.getSelectedRow();
        if (row < 0) Ui.dialog(this, Ui.TEAL, "تنبيه", "اختر طالباً من الجدول أولاً.", "حسناً");
        return row < 0 ? null : students.get(row);
    }

    private void grade(String text) {
        EnrollmentDTO e = selected();
        if (e == null) return;
        try {
            double value = Double.parseDouble(text.trim());
            if (!(value >= 0 && value <= 100)) throw new NumberFormatException();
            app.act(() -> app.gateway().grade(e.courseId(), e.studentId(), value), this::load);
        } catch (NumberFormatException ex) {
            Ui.dialog(this, Ui.RED, "بيانات غير صحيحة", "الدرجة رقم من 0 إلى 100.", "حسناً");
        }
    }

    private void complete() {
        EnrollmentDTO e = selected();
        if (e != null && Ui.confirm(this, "تأكيد الإكمال", "تسجيل إكمال " + e.studentName() + " للدورة؟"))
            app.act(() -> app.gateway().complete(e.courseId(), e.studentId()), this::load);
    }

    private void remove() {
        EnrollmentDTO e = selected();
        if (e != null && Ui.confirm(this, "تأكيد الإلغاء", "إلغاء تسجيل " + e.studentName() + "؟"))
            app.act(() -> app.gateway().removeStudent(e.courseId(), e.studentId()), this::load);
    }
}
