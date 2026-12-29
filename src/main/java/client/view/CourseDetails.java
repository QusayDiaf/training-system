package client.view;

import shared.dto.*;
import javax.swing.*;
import java.awt.*;
import java.util.List;
import static client.view.Ui.*;

final class CourseDetails {
    private CourseDetails() {}

    static boolean show(Page parent, CourseDTO c, List<CourseDTO> all, List<Long> ids,
                        List<EnrollmentDTO> mine, boolean student, boolean joined) {
        var needs = all.stream().filter(x -> ids.contains(x.id())).map(x -> {
            boolean done = mine.stream().anyMatch(e -> e.courseId() == x.id() && e.status().equals("COMPLETED"));
            if (!student) return x.title();
            return x.title() + (done ? "  (مكتملة)" : "  (مطلوبة)");
        }).toList();
        boolean missing = ids.stream().anyMatch(id -> mine.stream().noneMatch(e ->
                e.courseId() == id && e.status().equals("COMPLETED")));
        var requirements = new JTextArea(needs.isEmpty() ? "لا توجد" : String.join("، ",needs),2,25);
        requirements.setLineWrap(true);
        requirements.setWrapStyleWord(true);
        requirements.setEditable(false);
        requirements.setForeground(MUTED);
        requirements.setOpaque(false);
        var heading = new JTextArea(c.title(),1,25);
        heading.setFont(title("").getFont());
        heading.setForeground(INK);
        heading.setEditable(false);
        heading.setOpaque(false);
        heading.setLineWrap(true);
        heading.setWrapStyleWord(true);
        heading.setSize(440,Short.MAX_VALUE);
        var body = stack(12,heading,note(c.instructorName() + "   •   " + Labels.type(c.courseType())
                        + (c.certificateAccredited() ? " معتمدة" : "")),
                split(note("فتح التسجيل"),new JLabel(Labels.TIME.format(c.registrationStart()))),
                split(note("إغلاق التسجيل"),new JLabel(Labels.TIME.format(c.registrationEnd()))),
                split(note("بداية الدورة"),new JLabel(Labels.TIME.format(c.startDate()))),
                split(note("نهاية الدورة"),new JLabel(Labels.TIME.format(c.endDate()))),
                split(note("المقاعد المتاحة"),new JLabel(c.availableSeats() + " من " + c.capacity())),
                field("المتطلبات السابقة",scroll(requirements)),
                label(!student ? Labels.registration(c) : joined ? "لديك تسجيل سابق في هذه الدورة" : !c.registrationOpen() ? "التسجيل غير متاح حالياً"
                        : missing ? "أكمل المتطلبات أولاً" : c.availableSeats() == 0 ?
                        "لا توجد مقاعد. يمكنك الانضمام لقائمة الانتظار." : "التسجيل متاح الآن",15,BRONZE,true));
        body.setPreferredSize(new Dimension(440,body.getPreferredSize().height));
        boolean canJoin = student && !joined && !missing && c.registrationOpen();
        String action = c.availableSeats() > 0 ? "تأكيد التسجيل" : "انضم لقائمة الانتظار";
        return prompt(parent,"تفاصيل الدورة",body,canJoin ? new String[]{action,"رجوع"} : new String[]{"رجوع"}) && canJoin;
    }
}
