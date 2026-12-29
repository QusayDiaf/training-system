package client.view;

import shared.dto.EnrollmentDTO;
import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import static client.view.Ui.*;

public class EnrollmentView extends Page {
    private final DataTable table = new DataTable("الدورة","الحالة","تاريخ الطلب","ترتيب الانتظار","الدرجة من 100");
    private final JButton cancel = button("إلغاء التسجيل",true,this::cancel);
    private final JComboBox<String> filter = new JComboBox<>(new String[]{"كل الحالات","مسجّل","في الانتظار","مكتملة","ملغاة"});
    private record Entry(EnrollmentDTO item,int position) {}
    private List<Entry> all = List.of(), shown = List.of();

    public EnrollmentView(Shell app) {
        super(app,"تسجيلاتي ودرجاتي","تابع حالة التسجيل وترتيب الانتظار والنتائج");
        refreshButton();
        var box = card(new BorderLayout(0,14),16);
        box.add(split(filter,note("الشرطة تعني أن الدرجة لم تُرصد")),BorderLayout.NORTH);
        table.widths(195,105,143,118,118);
        box.add(table);
        paintButton(cancel,LATTE,DANGER);
        cancel.setEnabled(false);
        box.add(row(cancel,button("استكشف الدورات",false,() -> app.go("courses"))),BorderLayout.SOUTH);
        add(box);
        table.onSelect(() -> {
            int i = table.index();
            var status = i >= 0 ? shown.get(i).item().status() : "";
            cancel.setEnabled(status.equals("ENROLLED") || status.equals("WAITLISTED"));
            cancel.setText(status.equals("WAITLISTED") ? "مغادرة الانتظار" : "إلغاء التسجيل");
        });
        filter.addActionListener(e -> fill());
    }

    public void reload() {
        app.run(() -> {
            List<Entry> list = new ArrayList<>();
            for (var e : app.gateway().myEnrollments()) list.add(new Entry(e,
                    e.status().equals("WAITLISTED") ? app.gateway().waitlistPosition(e.courseId()) : 0));
            return list;
        },list -> { all = list; fill(); });
    }

    private void fill() {
        shown = all.stream().filter(l -> filter.getSelectedIndex() == 0 ||
                Labels.status(l.item().status()).equals(filter.getSelectedItem())).toList();
        table.fill(shown.stream().map(l -> new Object[]{l.item().courseTitle(),Labels.status(l.item().status()),
                Labels.DATE.format(l.item().enrolledAt()),l.position() > 0 ? l.position() : "—",Labels.score(l.item())}).toList(),
                all.isEmpty() ? "لم تسجّل في أي دورة بعد" : "لا توجد تسجيلات بهذه الحالة");
    }

    private void cancel() {
        if (table.index() < 0) return;
        var item = shown.get(table.index()).item();
        if (confirm(this,cancel.getText(),"هل تريد " + cancel.getText() + " في دورة " + item.courseTitle() + "؟"))
            app.act(() -> app.gateway().cancel(item.courseId()),this::reload);
    }
}
