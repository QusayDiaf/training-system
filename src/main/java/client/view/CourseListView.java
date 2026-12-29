package client.view;

import shared.dto.CourseDTO;
import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import static client.view.Ui.*;

public class CourseListView extends Page {
    private final DataTable table = new DataTable("الدورة","المدرّب","المسجّلون","البداية","التسجيل");
    private final JTextField search = search("ابحث عن دورة أو مدرّب",this::fill);
    private final long teacherId;
    private List<CourseDTO> catalog = List.of();
    private List<CourseDTO> courses = List.of(),shown = List.of();

    public CourseListView(Shell app,long teacherId,Consumer<CourseDTO> students,Consumer<CourseDTO> edit) {
        super(app,teacherId == 0 ? "إدارة الدورات" : "دوراتي","اختر دورة لعرض كشف الطلاب");
        this.teacherId = teacherId;
        refreshButton();
        var box = card(new BorderLayout(0,14),16);
        box.add(search,BorderLayout.NORTH);
        table.widths(190,140,95,140,110);
        box.add(table);
        JButton roster = iconButton("users","عرض الطلاب",true,() -> students.accept(shown.get(table.index())));
        JPanel actions = row(roster,button("تفاصيل الدورة",false,() -> {
            CourseDTO selected = shown.get(table.index());
            app.run(() -> app.gateway().prerequisites(selected.id()),ids ->
                    CourseDetails.show(this,selected,catalog,ids,List.of(),false,false));
        }));
        if (edit != null) {
            tools.add(iconButton("plus","دورة جديدة",true,() -> edit.accept(null)));
            actions.add(button("تعديل الدورة",false,() -> edit.accept(shown.get(table.index()))));
        }
        actions.setVisible(false);
        table.onSelect(() -> actions.setVisible(table.index() >= 0));
        box.add(actions,BorderLayout.SOUTH);
        add(box);
    }

    public void reload() {
        app.run(() -> app.gateway().courses(),list -> {
            catalog = list;
            courses = list.stream().filter(c -> teacherId == 0 || c.instructorId() == teacherId).toList();
            fill();
        });
    }

    private void fill() {
        String q = search.getText().strip().toLowerCase(Locale.ROOT);
        shown = courses.stream().filter(c -> (c.title()+" "+c.instructorName()).toLowerCase(Locale.ROOT).contains(q)).toList();
        table.fill(shown.stream().map(c -> new Object[]{c.title(),c.instructorName(),
                (c.capacity()-c.availableSeats()) + " من " + c.capacity(),Labels.DATE.format(c.startDate()),
                Labels.registration(c)}).toList(),"لا توجد دورات مطابقة");
    }
}
