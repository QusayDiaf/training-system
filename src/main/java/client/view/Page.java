package client.view;

import javax.swing.*;
import java.awt.*;

/** أساس كل صفحة: عنوان، ومحتوى، وأزرار. */
public abstract class Page extends JPanel {
    protected final Shell app;

    protected Page(Shell app, String title) {
        super(new BorderLayout(0, 12));
        this.app = app;
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        JLabel l = new JLabel(title);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 21f));
        l.setForeground(Ui.TEAL);
        l.setBorder(BorderFactory.createMatteBorder(0, 0, 3, 0, Ui.TEAL));
        add(l, BorderLayout.NORTH);
    }

    public abstract void reload();
}
