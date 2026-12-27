package client.view;

import shared.dto.EnrollmentDTO;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class EnrollmentView extends Page {
    private final DefaultTableModel model = Ui.model("الدورة", "الحالة", "ترتيب الانتظار", "الدرجة");
    private final JTable table = Ui.table(model);
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private List<EnrollmentDTO> items = List.of();

    public EnrollmentView(Shell app) {
        super(app, "تسجيلاتي ودرجاتي");
        center.add(new JScrollPane(table), "table");
        center.add(new JLabel("لم تسجل في أي دورة بعد", SwingConstants.CENTER), "empty");
        add(center);
        add(Ui.row(Ui.button("ألغِ التسجيل", true, this::cancel), Ui.button("تحديث", false, this::reload)),
                BorderLayout.SOUTH);
    }

    private record Line(EnrollmentDTO item, int position) {}

    public void reload() {
        app.run(() -> {
            List<Line> lines = new ArrayList<>();
            for (EnrollmentDTO e : app.gateway().myEnrollments())
                lines.add(new Line(e, e.status().equals("WAITLISTED") ? app.gateway().waitlistPosition(e.courseId()) : 0));
            return lines;
        }, lines -> {
            items = lines.stream().map(Line::item).toList();
            model.setRowCount(0);
            for (Line l : lines) model.addRow(new Object[]{l.item().courseTitle(), Labels.status(l.item().status()),
                    l.position() == 0 ? "-" : l.position(), l.item().finalScore() == null ? "-" : l.item().finalScore()});
            cards.show(center, items.isEmpty() ? "empty" : "table");
        });
    }

    private void cancel() {
        int row = table.getSelectedRow();
        if (row < 0 || items.get(row).status().equals("COMPLETED")) return;
        EnrollmentDTO e = items.get(row);
        if (Ui.confirm(this, "تأكيد الإلغاء", "هل تريد إلغاء تسجيلك في " + e.courseTitle() + "؟"))
            app.act(() -> app.gateway().cancel(e.courseId()), this::reload);
    }
}
