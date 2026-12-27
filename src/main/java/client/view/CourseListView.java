package client.view;

import shared.dto.CourseDTO;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;

/** "دوراتي" للمدرّب و"إدارة الدورات" للأدمن. */
public class CourseListView extends Page {
    private final DefaultTableModel model = Ui.model("الدورة", "المدرّب", "المسجلون", "البداية");
    private final long teacherId;
    private List<CourseDTO> courses = List.of();

    public CourseListView(Shell app, long teacherId, Consumer<CourseDTO> onEdit) {
        super(app, teacherId == 0 ? "إدارة الدورات" : "دوراتي");
        this.teacherId = teacherId;
        JTable table = Ui.table(model);
        add(new JScrollPane(table));
        JButton students = Ui.button("عرض الطلاب", true, () -> app.go("roster"));
        if (teacherId != 0) {
            add(Ui.row(students), BorderLayout.SOUTH);
        } else {
            add(Ui.row(Ui.button("دورة جديدة", true, () -> onEdit.accept(null)), Ui.button("تعديل", false, () -> {
                int row = table.getSelectedRow();
                if (row >= 0) onEdit.accept(courses.get(row));
            }), students), BorderLayout.SOUTH);
        }
    }

    public void reload() {
        app.run(() -> app.gateway().courses(), list -> {
            courses = list.stream().filter(c -> teacherId == 0 || c.instructorId() == teacherId).toList();
            model.setRowCount(0);
            for (CourseDTO c : courses) model.addRow(new Object[]{c.title(), c.instructorName(),
                    (c.capacity() - c.availableSeats()) + " من " + c.capacity(), c.startDate().toLocalDate()});
        });
    }
}
