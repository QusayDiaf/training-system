package client.view;

import client.controller.TrainingGateway.Role;
import javax.swing.*;
import java.awt.*;
import java.util.*;

/** الشريط الجانبي (يمين) وصفحاته حسب الدور. */
public class MainView extends JPanel {
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JPanel side = new JPanel();
    private final Map<String, Page> pages = new HashMap<>();
    private final Map<String, JButton> menu = new HashMap<>();

    public MainView(Role role, String name, Runnable onLogout) {
        super(new BorderLayout());
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBackground(Ui.TEAL);
        side.setBorder(BorderFactory.createEmptyBorder(18, 12, 18, 12));
        String portal = switch (role) {
            case STUDENT -> "بوابة الطالب";
            case TRAINER -> "بوابة المدرّب";
            case ADMIN -> "لوحة الأدمن";
        };
        for (String text : new String[]{portal, name}) {
            JLabel l = new JLabel(text);
            l.setForeground(Color.WHITE);
            l.setFont(l.getFont().deriveFont(text.equals(portal) ? 19f : 13f));
            side.add(l);
        }
        side.add(Box.createVerticalStrut(16));
        JPanel aside = new JPanel(new BorderLayout());
        aside.setBackground(Ui.TEAL);
        aside.setPreferredSize(new Dimension(210, 0));
        aside.add(side);
        add(aside, BorderLayout.LINE_START);
        add(content);
        JButton out = Ui.button("خروج", true, onLogout);
        out.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Color.WHITE),
                BorderFactory.createEmptyBorder(8, 0, 8, 0)));
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBackground(Ui.TEAL);
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 12, 18, 12));
        bottom.add(out);
        aside.add(bottom, BorderLayout.SOUTH);
    }

    /** title = null لصفحة فرعية لا تظهر في الشريط. */
    public void addPage(String id, String title, Page page) {
        pages.put(id, page);
        content.add(page, id);
        if (title == null) return;
        JButton b = Ui.button(title, true, () -> open(id));
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        menu.put(id, b);
        side.add(b);
        side.add(Box.createVerticalStrut(8));
    }

    public void open(String id) {
        if (menu.containsKey(id)) menu.forEach((key, b) -> {
            b.setBackground(key.equals(id) ? Color.WHITE : Ui.TEAL);
            b.setForeground(key.equals(id) ? Ui.TEAL : Color.WHITE);
        });
        cards.show(content, id);
        pages.get(id).reload();
    }
}
