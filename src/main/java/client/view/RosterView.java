package client.view;

import shared.dto.*;
import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import static client.view.Ui.*;

public class RosterView extends Page {
    private final JComboBox<String> course = new JComboBox<>();
    private final JComboBox<String> filter = new JComboBox<>(new String[]{"جميع الطلاب","مسجّل","في الانتظار","مكتملة","ملغاة"});
    private final DataTable table = new DataTable("الطالب","رقم الملف","الحالة","تاريخ الطلب","الدرجة");
    private final JTextField score = new JTextField(6);
    private final JButton save = button("حفظ الدرجة",true,this::grade);
    private final JButton complete = button("تأكيد الإكمال",false,this::complete);
    private final JButton remove = button("إلغاء الطلب",true,this::remove);
    private final long teacherId;
    private final Long ownStudent;
    private List<CourseDTO> courses = List.of();
    private List<EnrollmentDTO> students = List.of(),shown = List.of();
    private boolean loading;
    private long selectedId;

    public RosterView(Shell app,long teacherId,Long ownStudent) {
        super(app,teacherId == 0 ? "سجل الطلاب" : "الطلاب والدرجات",teacherId == 0 ?
                "راجع طلبات التسجيل والانتظار لكل دورة" : "اختر الطالب لرصد الدرجة أو تأكيد إكمال الدورة");
        this.teacherId = teacherId;
        this.ownStudent = ownStudent;
        refreshButton();
        var box = card(new BorderLayout(0,16),16);
        box.add(split(course,filter),BorderLayout.NORTH);
        table.widths(180,100,120,150,90);
        box.add(table);
        paintButton(remove,LATTE,DANGER);
        score.addActionListener(e -> save.doClick());
        box.add(teacherId == 0 ? row(remove) : row(note("الدرجة من 100"),score,save,complete),BorderLayout.SOUTH);
        add(box);
        course.addActionListener(e -> {
            if (loading || course.getSelectedIndex() < 0) return;
            selectedId = courses.get(course.getSelectedIndex()).id();
            load();
        });
        filter.addActionListener(e -> fill());
        table.onSelect(this::selection);
        selection();
    }

    public void select(long id) {
        selectedId = id;
        filter.setSelectedIndex(0);
    }

    public void reload() {
        app.run(() -> app.gateway().courses(),list -> {
            courses = list.stream().filter(c -> teacherId == 0 || c.instructorId() == teacherId).toList();
            loading = true;
            course.removeAllItems();
            for (var c : courses) {
                course.addItem(c.title() + "    ·    " + "\u200E#" + c.id());
                if (c.id() == selectedId) course.setSelectedIndex(course.getItemCount()-1);
            }
            loading = false;
            selectedId = courses.isEmpty() ? 0 : courses.get(course.getSelectedIndex()).id();
            load();
        });
    }

    private void load() { load(null); }

    private void load(Long keepStudent) {
        students = List.of();
        fill();
        long id = selectedId;
        if (id != 0) app.run(() -> app.gateway().roster(id),list -> {
            students = list;
            fill();
            for (int i = 0; i < shown.size(); i++) {
                if (Objects.equals(shown.get(i).studentId(),keepStudent)) table.select(i);
            }
        });
    }

    private void fill() {
        shown = students.stream().filter(r -> filter.getSelectedIndex() == 0 ||
                Labels.status(r.status()).equals(filter.getSelectedItem())).toList();
        table.fill(shown.stream().map(e -> new Object[]{e.studentName(),e.studentId(),Labels.status(e.status()),
                Labels.DATE.format(e.enrolledAt()),Labels.score(e)}).toList(),courses.isEmpty() ?
                "لا توجد دورات" : "لا توجد طلبات مطابقة");
    }

    private void selection() {
        var e = table.index() < 0 ? null : shown.get(table.index());
        boolean active = e != null && e.status().equals("ENROLLED");
        boolean waiting = e != null && e.status().equals("WAITLISTED");
        boolean other = e != null && !Objects.equals(ownStudent,e.studentId());
        save.setEnabled(other && (active || e.status().equals("COMPLETED")));
        score.setEnabled(save.isEnabled());
        score.setText(e == null || e.finalScore() == null ? "" : Labels.score(e));
        complete.setEnabled(other && active);
        remove.setEnabled(active || waiting);
        remove.setText(waiting ? "إزالة من الانتظار" : "إلغاء التسجيل");
    }

    private void grade() {
        var e = shown.get(table.index());
        try {
            var value = new BigDecimal(score.getText().strip().replace('٫','.').replace(',','.'));
            if (score.getText().toLowerCase(java.util.Locale.ROOT).contains("e") || value.scale() > 2 || value.signum() < 0 || value.compareTo(BigDecimal.valueOf(100)) > 0)
                throw new NumberFormatException();
            app.act(() -> app.gateway().grade(e.courseId(),e.studentId(),value.doubleValue()),() -> {
                dialog(this,SUCCESS,"حُفظت الدرجة",e.studentName() + "    ·    " + value,"حسناً");
                load(e.studentId());
            });
        } catch (NumberFormatException ex) {
            dialog(this,DANGER,"درجة غير صحيحة","أدخل رقماً من 0 إلى 100 بمنزلتين عشريتين كحد أقصى.","حسناً");
        }
    }

    private void complete() {
        var e = shown.get(table.index());
        if (confirm(this,"تأكيد الإكمال","هل أكمل " + e.studentName() + " الدورة؟" +
                (e.finalScore() == null ? " لم تُرصد درجة بعد." : "")))
            app.act(() -> app.gateway().complete(e.courseId(),e.studentId()),this::load);
    }

    private void remove() {
        var e = shown.get(table.index());
        if (confirm(this,remove.getText(),"تأكيد إلغاء طلب " + e.studentName() + " في " + e.courseTitle() + "؟"))
            app.act(() -> app.gateway().removeStudent(e.courseId(),e.studentId()),this::load);
    }
}
