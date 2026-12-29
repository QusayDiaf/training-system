package client.view;

import shared.dto.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import static client.view.Ui.*;

public class CourseView extends Page {
    private final JTextField search = search("ابحث عن دورة أو مدرّب",this::fill);
    private final JComboBox<String> filter = new JComboBox<>(new String[]{
            "كل الدورات","مفتوحة للتسجيل","مقاعد متاحة","قائمة انتظار","دورات بشهادة","ورش تقنية"});
    private final JPanel grid = panel(new GridLayout(0,3,14,14));
    private final JScrollPane pane = vertical(grid);
    private List<CourseDTO> all = List.of();
    private List<EnrollmentDTO> mine = List.of();

    public CourseView(Shell app) {
        super(app,"استكشف الدورات","اطّلع على المواعيد والمتطلبات قبل التسجيل");
        refreshButton();
        filter.addActionListener(e -> fill());
        var body = panel(new BorderLayout(0,12));
        body.add(split(search,filter),BorderLayout.NORTH);
        body.add(pane);
        pane.addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) {
                int n = pane.getWidth() < 802 ? 2 : 3;
                if (((GridLayout) grid.getLayout()).getColumns() != n) {
                    grid.setLayout(new GridLayout(0,n,14,14));
                    grid.revalidate();
                }
            }
        });
        add(body);
    }

    private record Data(List<CourseDTO> courses,List<EnrollmentDTO> mine) {}

    public void reload() {
        app.run(() -> new Data(app.gateway().courses(),app.gateway().myEnrollments()),d -> {
            all = d.courses();
            mine = d.mine();
            fill();
        });
    }

    private boolean matches(CourseDTO c) {
        return switch(filter.getSelectedIndex()) {
            case 1 -> c.registrationOpen();
            case 2 -> c.registrationOpen() && c.availableSeats() > 0;
            case 3 -> c.registrationOpen() && c.availableSeats() == 0;
            case 4 -> c.courseType().equals("CERTIFICATION_COURSE");
            case 5 -> c.courseType().equals("TECHNICAL_WORKSHOP");
            default -> true;
        };
    }

    private void fill() {
        String q = search.getText().strip().toLowerCase(Locale.ROOT);
        grid.removeAll();
        for (var c : all) {
            if (matches(c) && (c.title()+" "+c.instructorName()).toLowerCase(Locale.ROOT).contains(q))
                grid.add(tile(c));
        }
        if (grid.getComponentCount() == 0) grid.add(note("لا توجد دورات مطابقة"));
        grid.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        grid.revalidate();
        grid.repaint();
        pane.getVerticalScrollBar().setValue(0);
    }

    private JPanel tile(CourseDTO c) {
        var card = card(new BorderLayout(0,12),12);
        var cover = Artwork.cover(c.id());
        var badge = label(Labels.type(c.courseType()),12,INK,true);
        badge.setBorder(pad(8,10,0,10));
        cover.add(badge,BorderLayout.NORTH);
        card.add(cover,BorderLayout.NORTH);
        var name = label(c.title(),16,INK,true);
        var info = label(c.instructorName() + "   /   " + Labels.DATE.format(c.startDate()),13,MUTED,false);
        String state = Labels.registration(c);
        var status = split(note("المتاح  " + c.availableSeats() + " من " + c.capacity()),chip(state,Labels.color(state)));
        var seats = new JProgressBar(0,c.capacity());
        seats.setValue(c.capacity()-c.availableSeats());
        seats.setForeground(GOLD);
        seats.setBackground(GRID);
        seats.setPreferredSize(new Dimension(0,5));
        card.add(stack(8,name,info,status,seats));
        var record = mine.stream().filter(e -> e.courseId() == c.id() && !e.status().equals("CANCELLED")).findFirst();
        String action = record.map(e -> Labels.status(e.status()) + "  ·  التفاصيل")
                .orElse(c.registrationOpen() ? "التفاصيل والتسجيل" : "عرض التفاصيل");
        card.add(button(action,record.isEmpty() && c.registrationOpen(),() -> details(c,record.isPresent())),BorderLayout.SOUTH);
        return card;
    }

    private void details(CourseDTO c,boolean joined) {
        app.run(() -> app.gateway().prerequisites(c.id()),ids -> {
            if (CourseDetails.show(this,c,all,ids,mine,true,joined)) enroll(c.id());
        });
    }

    private void enroll(long id) {
        app.run(() -> app.gateway().enroll(id),status -> {
            if (status.equals("WAITLISTED")) app.run(() -> app.gateway().waitlistPosition(id),position -> {
                dialog(this,WAITING,"قائمة الانتظار",position > 0 ? "ترتيبك الحالي في القائمة " + position :
                        "راجع تسجيلاتك لمعرفة الحالة الحالية.","حسناً");
                reload();
            });
            else {
                dialog(this,SUCCESS,"تم التسجيل","أُضيفت الدورة إلى جدولك.","حسناً");
                reload();
            }
        });
    }
}
