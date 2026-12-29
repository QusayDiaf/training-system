package client.view;

import client.controller.TrainingGateway.Account;
import shared.dto.CourseDTO;
import javax.swing.*;
import java.awt.*;
import java.time.*;
import java.time.format.ResolverStyle;
import java.util.*;
import java.util.List;
import static client.view.Ui.*;

public class CourseFormView extends Page {
    private final JTextField name = new JTextField(16), capacity = new JTextField(), regStart = new JTextField(),
            regEnd = new JTextField(), start = new JTextField(), end = new JTextField();
    private final JComboBox<String> type = new JComboBox<>(new String[]{"دورة بشهادة","ورشة تقنية"});
    private final JComboBox<String> teacher = new JComboBox<>();
    private final JCheckBox accredited = new JCheckBox("شهادة معتمدة");
    private final JPanel prerequisites = panel(new GridLayout(0,2,8,8));
    private final Map<Long,JCheckBox> options = new LinkedHashMap<>();
    private final JButton save = button("حفظ الدورة",true,this::save);
    private final JScrollPane scroll;
    private List<Account> teachers = List.of();
    private CourseDTO editing,pending;

    public CourseFormView(Shell app) {
        super(app,"دورة جديدة","حدّد بيانات الدورة وفترة التسجيل والمتطلبات السابقة");
        tools.add(iconButton("back","رجوع",false,() -> app.go("courses")));
        var grid = panel(new GridLayout(0,2,18,14));
        accredited.setOpaque(false);
        grid.add(field("عنوان الدورة",name));
        grid.add(field("النوع",type));
        grid.add(field("المدرّب",teacher));
        grid.add(field("عدد المقاعد",capacity));
        grid.add(field("فتح التسجيل",regStart));
        grid.add(field("إغلاق التسجيل",regEnd));
        grid.add(field("بداية الدورة",start));
        grid.add(field("نهاية الدورة",end));
        var box = card(new BorderLayout(),20);
        box.add(stack(16,grid,note("صيغة التاريخ والوقت     \u200E2027-01-05 09:00:00"),accredited,
                new JSeparator(),title("المتطلبات السابقة"),prerequisites));
        scroll = vertical(box);
        add(scroll);
        add(row(save,button("إلغاء",false,() -> app.go("courses"))),BorderLayout.SOUTH);
    }

    @Override
    public void applyComponentOrientation(ComponentOrientation orientation) {
        super.applyComponentOrientation(orientation);
        for (var input : List.of(regStart,regEnd,start,end)) {
            input.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
            input.setHorizontalAlignment(JTextField.RIGHT);
        }
    }

    public void edit(CourseDTO c) { pending = c; }

    private record Data(List<Account> users,List<CourseDTO> courses,List<Long> required) {}

    public void reload() {
        CourseDTO c = pending;
        editing = c;
        pending = null;
        save.setEnabled(false);
        heading.setText(c == null ? "دورة جديدة" : "تعديل الدورة");
        app.run(() -> new Data(app.gateway().users(),app.gateway().courses(),
                c == null ? List.of() : app.gateway().prerequisites(c.id())),data -> {
            teachers = data.users().stream().filter(u -> u.instructorId() != null).toList();
            teacher.removeAllItems();
            teachers.forEach(u -> teacher.addItem(u.fullName()));
            if (c != null) {
                teacher.setSelectedIndex(-1);
                for(int i = 0; i < teachers.size(); i++)
                    if (teachers.get(i).instructorId() == c.instructorId()) teacher.setSelectedIndex(i);
            }
            name.setText(c == null ? "" : c.title());
            capacity.setText(c == null ? "20" : String.valueOf(c.capacity()));
            var day = LocalDate.now().atTime(9,0);
            regStart.setText(Labels.TIME.format(c == null ? day : c.registrationStart()));
            regEnd.setText(Labels.TIME.format(c == null ? day.plusDays(7) : c.registrationEnd()));
            start.setText(Labels.TIME.format(c == null ? day.plusDays(8) : c.startDate()));
            end.setText(Labels.TIME.format(c == null ? day.plusDays(15) : c.endDate()));
            type.setSelectedIndex(c != null && c.courseType().equals("TECHNICAL_WORKSHOP") ? 1 : 0);
            accredited.setSelected(c != null && c.certificateAccredited());
            options.clear();
            prerequisites.removeAll();
            for(var course : data.courses()) {
                if (c != null && course.id() == c.id()) continue;
                var box = new JCheckBox();
                box.putClientProperty("html.disable",true);
                box.setText(course.title());
                box.setSelected(data.required().contains(course.id()));
                box.setOpaque(false);
                options.put(course.id(),box);
                prerequisites.add(box);
            }
            if (options.isEmpty()) prerequisites.add(note("لا توجد دورات أخرى"));
            prerequisites.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            prerequisites.revalidate();
            prerequisites.repaint();
            scroll.getVerticalScrollBar().setValue(0);
            if (teachers.isEmpty()) teacher.addItem("عيّن مدرّباً من صفحة المستخدمين أولاً");
            teacher.setEnabled(!teachers.isEmpty());
            save.setEnabled(!teachers.isEmpty());
        });
    }

    private static LocalDateTime time(JTextField f) {
        return LocalDateTime.parse(f.getText().strip(),Labels.TIME.withResolverStyle(ResolverStyle.STRICT));
    }

    private void save() {
        try {
            String text = name.getText().strip();
            if (text.isBlank() || text.codePointCount(0,text.length()) > 150)
                throw new IllegalArgumentException("أدخل عنواناً من حرف واحد إلى 150 حرفاً.");
            if (teachers.isEmpty() || teacher.getSelectedIndex() < 0) throw new IllegalArgumentException("اختر مدرّباً للدورة.");
            int seats = Integer.parseInt(capacity.getText().strip());
            if (seats <= 0) throw new NumberFormatException();
            var a = time(regStart);
            var b = time(regEnd);
            var s = time(start);
            var e = time(end);
            if (!a.isBefore(b) || b.isAfter(s) || !s.isBefore(e))
                throw new IllegalArgumentException("راجع ترتيب المواعيد. يجب إغلاق التسجيل عند بداية الدورة أو قبلها.");
            var t = teachers.get(teacher.getSelectedIndex());
            var now = LocalDateTime.now();
            var dto = new CourseDTO(editing == null ? 0 : editing.id(),text,
                    type.getSelectedIndex() == 1 ? "TECHNICAL_WORKSHOP" : "CERTIFICATION_COURSE",
                    t.instructorId(),t.fullName(),seats,seats,a,b,s,e,accredited.isSelected(),
                    !now.isBefore(a) && now.isBefore(b));
            Set<Long> needs = new HashSet<>();
            options.forEach((id,box) -> { if (box.isSelected()) needs.add(id); });
            app.act(() -> app.gateway().saveCourse(dto,needs),() -> app.go("courses"));
        } catch (NumberFormatException ex) {
            dialog(this,DANGER,"عدد المقاعد","أدخل عدداً صحيحاً أكبر من صفر.","حسناً");
        } catch (DateTimeException ex) {
            dialog(this,DANGER,"موعد غير صحيح","استخدم الصيغة \u200E2027-01-05 09:00:00","حسناً");
        } catch (IllegalArgumentException ex) {
            dialog(this,DANGER,"بيانات ناقصة",ex.getMessage(),"حسناً");
        }
    }
}
