package client.view;

import client.controller.TrainingGateway.*;
import shared.dto.CourseDTO;
import javax.swing.*;
import java.awt.*;
import java.time.*;
import java.util.List;
import static client.view.Ui.*;

public class DashboardView extends Page {
    private final Account me;
    private final Role role;
    private final JPanel results = panel(new GridLayout(0,1,0,8));
    private final JPanel occupancy = card(new BorderLayout(16,0),18);
    private final JPanel stats = panel(new GridLayout(1,3,14,0));
    private final JPanel upcoming = panel(new GridLayout(0,1,0,4));

    public DashboardView(Shell app, Account me, Role role) {
        super(app,switch (role) {
            case STUDENT -> "لوحة الطالب";
            case TRAINER -> "لوحة المدرّب";
            case ADMIN -> "لوحة التحكم";
        },"");
        this.me = me;
        this.role = role;
        refreshButton();
        boolean student = role == Role.STUDENT;
        tools.add(iconButton(role == Role.ADMIN ? "plus" : student ? "courses" : "users",switch(role) {
            case STUDENT -> "استكشف الدورات";
            case TRAINER -> "الطلاب والدرجات";
            case ADMIN -> "إضافة دورة";
        },true,() -> app.go(student ? "courses" : role == Role.ADMIN ? "form" : "roster")));
        var box = card(new BorderLayout(0,10),18);
        box.add(split(title("الدورات القادمة والجارية"),button("عرض الجدول",false,() -> app.go("schedule"))),
                BorderLayout.NORTH);
        box.add(upcoming);
        var grades = card(new BorderLayout(0,10),18);
        grades.add(split(title("نتائج الدورات"),button("جميع التسجيلات",false,() -> app.go("mine"))),
                BorderLayout.NORTH);
        grades.add(results);
        add(vertical(student ? stack(16,stats,box,grades) : stack(16,stats,box,occupancy)));
    }

    public void reload() {
        app.run(() -> ScheduleView.load(app.gateway(),me,role),data -> {
            stats.removeAll();
            if (role == Role.STUDENT) {
                metric("courses","دورات مسجّلة",data.count("ENROLLED"),BRONZE);
                metric("clock","في الانتظار",data.count("WAITLISTED"),WAITING);
                metric("mine","دورات مكتملة",data.count("COMPLETED"),SUCCESS);
                results.removeAll();
                data.records().stream().filter(e -> e.finalScore() != null && !e.status().equals("CANCELLED"))
                        .limit(3).forEach(e -> {
                            var score = new JProgressBar(0,100);
                            score.setValue(e.finalScore().intValue());
                            score.setForeground(GOLD);
                            score.setPreferredSize(new Dimension(164,8));
                            var result = row(label(Labels.score(e)+" من 100",15,SUCCESS,true),score);
                            var name = label(e.courseTitle(),16,INK,true);
                            name.setIcon(Artwork.icon("award",21,SUCCESS));
                            name.setIconTextGap(12);
                            var item = split(name,result);
                            item.setBorder(pad(0,8,6,8));
                            results.add(item);
                        });
                if (results.getComponentCount() == 0) results.add(note("ستظهر نتائجك هنا بعد رصد الدرجات"));
            } else {
                var list = data.courses();
                showOccupancy(list);
                metric("courses","عدد الدورات",list.size(),BRONZE);
                metric("users","التسجيلات النشطة",list.stream().mapToLong(c -> c.capacity()-c.availableSeats()).sum(),WAITING);
                metric("schedule","مفتوحة للتسجيل",list.stream().filter(CourseDTO::registrationOpen).count(),SUCCESS);
            }
            List<CourseDTO> next = data.schedule().stream().filter(c -> c.endDate().isAfter(LocalDateTime.now()))
                    .limit(3).toList();
            upcoming.removeAll();
            if (next.isEmpty()) upcoming.add(note("لا توجد دورات قادمة أو جارية حالياً"));
            for(var c : next) {
                var name = label(c.title(),16,INK,true);
                var description = panel(new BorderLayout(12,0));
                description.add(symbol("courses",BRONZE,42),BorderLayout.LINE_START);
                description.add(stack(5,name,note(c.instructorName())));
                var row = split(description,stack(5,label(Labels.DATE.format(c.startDate()),14,INK,true),
                        note(c.startDate().toLocalTime().toString())));
                row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,GRID),
                        pad(10,8,8,8)));
                upcoming.add(row);
            }
            applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            revalidate();
            repaint();
        });
    }

    private void showOccupancy(List<CourseDTO> list) {
        long total = list.stream().mapToLong(CourseDTO::capacity).sum();
        long free = list.stream().mapToLong(CourseDTO::availableSeats).sum();
        int percent = total == 0 ? 0 : (int) Math.round(100d*(total-free)/total);
        var chart = new JPanel(new GridLayout(1,1)) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setStroke(new BasicStroke(9,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                int y = (getHeight()-76)/2;
                g.setColor(GRID);
                g.drawOval(8,y,76,76);
                g.setColor(GOLD);
                if (percent > 0) g.drawArc(8,y,76,76,90,(int)Math.round(-3.6*percent));
                g.dispose();
            }
        };
        chart.setOpaque(false);
        chart.setPreferredSize(new Dimension(92,92));
        var value = label(percent+"%",17,INK,true);
        value.setHorizontalAlignment(SwingConstants.CENTER);
        chart.add(value);
        occupancy.removeAll();
        occupancy.add(chart,BorderLayout.LINE_END);
        occupancy.add(stack(10,title("إشغال المقاعد"),note("المقاعد المحجوزة   " + (total-free) + " من " + total),
                note("المقاعد المتاحة   " + free)));
    }

    private void metric(String icon,String caption,long n,Color color) {
        var card = card(new BorderLayout(10,0),16);
        JLabel symbol = symbol(icon,color,44);
        card.add(symbol,BorderLayout.LINE_START);
        card.add(stack(5,label(String.valueOf(n),25,INK,true),label(caption,14,color,true)));
        stats.add(card);
    }
}
