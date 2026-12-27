package client.view;

import shared.dto.CourseDTO;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.*;
import java.util.List;

/** صفحة دورات الطالب مع التفاصيل. */
public class CourseView extends Page {
    private final DefaultTableModel model = Ui.model("الدورة", "النوع", "المقاعد المتاحة", "التسجيل");
    private final JTable table = Ui.table(model);
    private final JCheckBox openOnly = new JCheckBox("المفتوحة للتسجيل فقط");
    private List<CourseDTO> all = List.of(), shown = List.of();

    public CourseView(Shell app) {
        super(app, "الدورات المتاحة");
        openOnly.setOpaque(false);
        openOnly.addActionListener(e -> fill());
        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(openOnly, BorderLayout.NORTH);
        center.add(new JScrollPane(table));
        add(center);
        add(Ui.row(Ui.button("سجّل في الدورة", true, this::enroll), Ui.button("التفاصيل", false, this::details),
                Ui.button("تحديث", false, this::reload)), BorderLayout.SOUTH);
    }

    public void reload() { app.run(() -> app.gateway().courses(), list -> { all = list; fill(); }); }

    private void fill() {
        shown = all.stream().filter(c -> !openOnly.isSelected() || c.registrationOpen()).toList();
        model.setRowCount(0);
        for (CourseDTO c : shown) model.addRow(new Object[]{c.title(), Labels.type(c.courseType()),
                c.availableSeats() + " من " + c.capacity(), c.registrationOpen() ? "مفتوح" : "مغلق"});
    }

    private CourseDTO selected() {
        int row = table.getSelectedRow();
        if (row < 0) Ui.dialog(this, Ui.TEAL, "تنبيه", "اختر دورة من الجدول أولاً.", "حسناً");
        return row < 0 ? null : shown.get(row);
    }

    private void enroll() {
        CourseDTO c = selected();
        if (c == null) return;
        app.run(() -> {
            String status = app.gateway().enroll(c.id());
            return status.equals("ENROLLED") ? 0 : app.gateway().waitlistPosition(c.id());
        }, position -> {
            if (position == 0) Ui.dialog(this, Ui.GREEN, "نجاح التسجيل", "تم تسجيلك في الدورة.", "حسناً");
            else Ui.dialog(this, Ui.ORANGE, "قائمة الانتظار", "الدورة ممتلئة. ترتيبك في الانتظار: " + position, "حسناً");
            reload();
        });
    }

    private void details() {
        CourseDTO c = selected();
        if (c == null) return;
        app.run(() -> app.gateway().prerequisites(c.id()), ids -> {
            String needs = String.join("، ", all.stream().filter(x -> ids.contains(x.id())).map(CourseDTO::title).toList());
            Ui.dialog(this, Ui.TEAL, c.title(), "<html>النوع: " + Labels.type(c.courseType())
                    + "<br>المدرّب: " + c.instructorName()
                    + "<br>المقاعد المتاحة: " + c.availableSeats() + " من " + c.capacity()
                    + "<br>التسجيل: من " + c.registrationStart().toLocalDate() + " إلى " + c.registrationEnd().toLocalDate()
                    + "<br>الدورة: من " + c.startDate().toLocalDate() + " إلى " + c.endDate().toLocalDate()
                    + "<br>المتطلبات السابقة: " + (needs.isEmpty() ? "لا يوجد" : needs) + "</html>", "رجوع");
        });
    }
}
