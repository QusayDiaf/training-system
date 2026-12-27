package client.view;

import javax.swing.*;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

public final class Ui {
    public static final Color TEAL = new Color(0x14566B), LIGHT = new Color(0xE3F0F4), GRID = new Color(0xB9C4BE),
            GREEN = new Color(0x1E7A3C), ORANGE = new Color(0x8F5300), RED = new Color(0xA32121);
    private Ui() {}

    public static JButton button(String text, boolean primary) {
        JButton b = new JButton(text);
        b.setUI(new BasicButtonUI());
        b.setBackground(primary ? TEAL : Color.WHITE);
        b.setForeground(primary ? Color.WHITE : TEAL);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(TEAL),
                BorderFactory.createEmptyBorder(8, 18, 8, 18)));
        return b;
    }

    public static JButton button(String text, boolean primary, Runnable action) {
        JButton b = button(text, primary);
        b.addActionListener(e -> action.run());
        return b;
    }

    public static JPanel row(JComponent... items) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        p.setOpaque(false);
        for (JComponent c : items) p.add(c);
        return p;
    }

    public static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    public static JTable table(DefaultTableModel model) {
        JTable t = new JTable(model);
        t.setRowHeight(32);
        t.setShowGrid(true);
        t.setGridColor(GRID);
        t.setSelectionBackground(LIGHT);
        t.setSelectionForeground(Color.BLACK);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.getTableHeader().setBackground(LIGHT);
        t.setFillsViewportHeight(true);
        return t;
    }

    /** رسالة بشريط عنوان ملون. ترجع true إذا ضغط المستخدم الزر الأول. */
    public static boolean dialog(Component parent, Color color, String title, String text, String... buttons) {
        JDialog d = new JDialog(SwingUtilities.getWindowAncestor(parent), Dialog.ModalityType.APPLICATION_MODAL);
        d.setUndecorated(true);
        boolean[] yes = {false};
        JLabel bar = new JLabel(title);
        bar.setOpaque(true);
        bar.setBackground(color);
        bar.setForeground(Color.WHITE);
        bar.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        JLabel body = new JLabel(text);
        body.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        JPanel actions = new JPanel();
        for (int i = 0; i < buttons.length; i++) {
            boolean first = i == 0;
            actions.add(button(buttons[i], first, () -> { yes[0] = first; d.dispose(); }));
        }
        JPanel box = new JPanel(new BorderLayout());
        box.setBorder(BorderFactory.createLineBorder(color, 2));
        box.add(bar, BorderLayout.NORTH);
        box.add(body);
        box.add(actions, BorderLayout.SOUTH);
        d.setContentPane(box);
        d.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        d.pack();
        d.setSize(Math.max(d.getWidth(), 340), d.getHeight());
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
        return yes[0];
    }

    public static boolean confirm(Component parent, String title, String text) {
        return dialog(parent, TEAL, title, text, "نعم", "لا");
    }
}
