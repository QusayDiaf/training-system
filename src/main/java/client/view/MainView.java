package client.view;

import client.controller.TrainingGateway.*;
import javax.swing.*;
import java.awt.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import static client.view.Ui.*;

public class MainView extends JPanel {
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JPanel groups = panel(new GridBagLayout());
    private final Map<String, Page> pages = new HashMap<>();
    private final Map<String, JButton> links = new HashMap<>();
    private final Map<String, Group> sections = new HashMap<>();
    private final Account account;
    private final Role role;
    private final Consumer<Role> change;
    private final Runnable logout;
    private final JLabel current = label("",13,INK,true);
    private final JLabel time = label("",18,INK,true), weekday = label("",13,INK,true), date = label("",12,MUTED,false);
    private final Timer clock = new Timer(1000,e -> updateTime());
    private static final Locale AR = Locale.forLanguageTag("ar");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE",AR);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("hh:mm a",AR);

    public MainView(Account account, Role role, Consumer<Role> change, Runnable logout, boolean demo) {
        super(new BorderLayout(10,0));
        this.account = account;
        this.role = role;
        this.change = change;
        this.logout = logout;
        setBackground(BG);
        setBorder(pad(10,10,10,10));
        var side = card(new BorderLayout(0,12),15);
        side.setBackground(BEIGE);
        side.setPreferredSize(new Dimension(260,0));
        var logo = label(BRAND,24,INK,true);
        logo.setIcon(Artwork.icon("logo",43,GOLD));
        logo.setIconTextGap(12);
        logo.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,
                new Color(0xE2D2B2)),pad(6,0,18,13)));
        side.add(logo,BorderLayout.NORTH);
        side.add(vertical(groups));
        var foot = label(demo ? "نسخة تجريبية" : BRAND + " للتدريب",12,MUTED,false);
        foot.setHorizontalAlignment(SwingConstants.CENTER);
        foot.setBorder(pad(10,0,5,0));
        side.add(foot,BorderLayout.SOUTH);
        add(side,BorderLayout.LINE_START);
        var workspace = panel(new BorderLayout());
        workspace.add(topBar(),BorderLayout.NORTH);
        workspace.add(content);
        add(workspace);
    }

    private JPanel topBar() {
        var bar = card(new BorderLayout(8,0),13);
        var crumbs = panel(new BorderLayout(6,0));
        String portal = switch (role) {
            case STUDENT -> "الطالب";
            case TRAINER -> "المدرّب";
            case ADMIN -> "الإدارة";
        };
        crumbs.setBorder(pad(0,0,0,10));
        crumbs.add(label(BRAND + "   /   " + portal + "   /",13,MUTED,false),BorderLayout.LINE_START);
        crumbs.add(current);
        bar.add(crumbs);
        var right = panel(new BorderLayout(16,0));
        time.setIcon(Artwork.icon("clock",18,BRONZE));
        time.setIconTextGap(10);
        right.add(time,BorderLayout.LINE_START);
        var day = stack(3,weekday,date);
        day.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,1,0,1,GRID),
                pad(0,16,0,16)));
        right.add(day);
        var profile = new JButton(Artwork.icon("down",15,MUTED));
        profile.setLayout(new BorderLayout());
        profile.setHorizontalAlignment(SwingConstants.TRAILING);
        profile.setMargin(new Insets(3,9,3,4));
        profile.setPreferredSize(new Dimension(69,43));
        profile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        var avatar = new JLabel(Artwork.icon("user",20,BRONZE)) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                int y = (getHeight()-34)/2;
                g.setColor(SAND);
                g.fillOval(0,y,34,34);
                g.setColor(SAND);
                g.drawOval(0,y,34,34);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        avatar.setPreferredSize(new Dimension(35,35));
        avatar.setHorizontalAlignment(SwingConstants.CENTER);
        profile.add(avatar,BorderLayout.LINE_START);
        profile.setToolTipText("قائمة الحساب");
        profile.getAccessibleContext().setAccessibleName("قائمة الحساب");
        profile.setBackground(Color.WHITE);
        profile.putClientProperty("JButton.buttonType","roundRect");
        profile.addActionListener(e -> accountMenu(profile));
        right.add(profile,BorderLayout.LINE_END);
        bar.add(right,BorderLayout.LINE_END);
        updateTime();
        return bar;
    }

    private void updateTime() {
        var now = LocalDateTime.now();
        time.setText(HOUR.format(now));
        weekday.setText(DAY.format(now));
        date.setText(Labels.DATE.format(now));
    }

    public void addNotify() { super.addNotify(); clock.start(); }
    public void removeNotify() { clock.stop(); super.removeNotify(); }

    private void accountMenu(JButton trigger) {
        var popup = new JPopupMenu();
        popup.setLayout(new BorderLayout(0,5));
        popup.setBackground(Color.WHITE);
        popup.setBorder(pad(9,9,9,9));
        var info = card(new BorderLayout(12,0),16);
        info.setBackground(BEIGE);
        info.add(new JLabel(Artwork.icon("user",28,BRONZE)),BorderLayout.LINE_START);
        info.add(stack(5,label(account.fullName(),15,INK,true),
                label(account.email(),13,MUTED,false),label(Labels.role(role),12,BRONZE,true)));
        popup.add(info,BorderLayout.NORTH);
        var actions = panel(new GridLayout(0,1,0,3));
        for (var next : account.roles()) {
            if (next == role) continue;
            var item = iconButton("users","التبديل إلى " + Labels.role(next),false,() -> {
                popup.setVisible(false);
                change.accept(next);
            });
            item.setHorizontalAlignment(SwingConstants.LEADING);
            actions.add(item);
        }
        var out = iconButton("exit","تسجيل الخروج",false,() -> {
            popup.setVisible(false);
            if (confirm(this,"تسجيل الخروج","هل تريد إنهاء الجلسة الحالية؟")) logout.run();
        });
        out.setHorizontalAlignment(SwingConstants.LEADING);
        out.setForeground(DANGER);
        actions.add(out);
        popup.add(actions);
        popup.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        popup.setPopupSize(280,popup.getPreferredSize().height);
        popup.show(trigger,0,trigger.getHeight()+10);
    }

    private class Group {
        final JPanel items = panel(new GridLayout(0,1,0,3));
        final JButton heading;
        final JLabel arrow = new JLabel();

        Group(String icon,String title) {
            heading = nav(icon,title,true,() -> expand(!items.isVisible()));
            heading.setLayout(new BorderLayout());
            heading.add(arrow,BorderLayout.LINE_END);
            var block = panel(new BorderLayout(0,2));
            block.add(heading,BorderLayout.NORTH);
            var branch = panel(new BorderLayout());
            branch.setBorder(BorderFactory.createCompoundBorder(pad(0,0,0,20),
                    BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,0,1,
                            new Color(0xDDC9A1)),pad(1,0,4,9))));
            branch.add(items);
            block.add(branch);
            var g = new GridBagConstraints();
            g.gridx = 0;
            g.weightx = 1;
            g.fill = GridBagConstraints.HORIZONTAL;
            g.insets = new Insets(2,0,2,0);
            groups.add(block,g);
            expand(true);
        }

        void expand(boolean open) {
            items.setVisible(open);
            items.getParent().setVisible(open);
            arrow.setIcon(Artwork.icon(open ? "down" : "left",15,open ? BRONZE : MUTED));
            heading.getAccessibleContext().setAccessibleDescription(open ? "طي المجموعة" : "فتح المجموعة");
            groups.revalidate();
            groups.repaint();
        }
    }

    private JButton nav(String icon,String text,boolean group,Runnable action) {
        var b = iconButton(icon,text,false,action);
        b.setHorizontalAlignment(SwingConstants.LEADING);
        b.setIconTextGap(10);
        b.setIcon(Artwork.icon(icon,group ? 18 : 16,group ? BRONZE : null));
        b.setFont(b.getFont().deriveFont(group ? Font.BOLD : Font.PLAIN,group ? 14f : 13f));
        b.setMargin(new Insets(5,10,5,10));
        b.setPreferredSize(new Dimension(175,group ? 42 : 38));
        if (group) paintButton(b,BEIGE,INK);
        else navState(b,false);
        return b;
    }

    private void navState(JButton b, boolean active) {
        paintButton(b,active ? CHAMPAGNE : BEIGE,active ? INK : MUTED);
        b.setFont(b.getFont().deriveFont(active ? Font.BOLD : Font.PLAIN));
    }

    private String section(String id) {
        return switch (id) {
            case "home" -> "الرئيسية";
            case "users" -> "الحسابات";
            case "schedule" -> "الجدولة الأكاديمية";
            default -> role == Role.STUDENT ? "التعلّم" : role == Role.TRAINER ? "التدريس" : "الدورات";
        };
    }

    public void addPage(String id, String title, Page page) {
        page.icon(id.equals("form") ? "plus" : id);
        pages.put(id,page);
        content.add(page,id);
        if (title == null) return;
        String text = id.equals("home") ? page.heading.getText() : title;
        JButton b = nav(id.equals("home") ? "chart" : id,text,false,() -> open(id));
        links.put(id,b);
        sections.computeIfAbsent(section(id),name -> new Group(id,name)).items.add(b);
    }

    public void open(String id) {
        String active = id.equals("form") ? "courses" : id;
        links.forEach((key,b) -> navState(b,key.equals(active)));
        sections.get(section(active)).expand(true);
        cards.show(content,id);
        var page = pages.get(id);
        page.reload();
        current.setText(page.heading.getText());
    }
}
