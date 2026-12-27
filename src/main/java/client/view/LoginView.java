package client.view;

import javax.swing.*;
import java.awt.*;
import java.util.function.BiConsumer;

public class LoginView extends JPanel {
    private final JTextField email = new JTextField(22);
    private final JPasswordField password = new JPasswordField(22);

    public LoginView(BiConsumer<String, String> onLogin) {
        super(new GridLayout(1, 2));
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Color.WHITE);
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.insets = new Insets(6, 6, 6, 6);
        g.fill = GridBagConstraints.HORIZONTAL;
        JLabel title = new JLabel("<html>نظام التسجيل في الدورات<br>وورش العمل</html>");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        title.setForeground(Ui.TEAL);
        Runnable send = () -> onLogin.accept(email.getText().trim(), new String(password.getPassword()));
        for (JComponent c : new JComponent[]{title, new JLabel("بوابة الطلاب والمدرّبين والإدارة"),
                new JLabel("البريد الإلكتروني"), email, new JLabel("كلمة المرور"), password,
                Ui.button("تسجيل الدخول", true, send)}) form.add(c, g);
        password.addActionListener(e -> send.run());
        add(form);
        add(new Art());
    }

    public void clear() { password.setText(""); }

    /** رسمة: لوحة دورة وقبعة تخرج ومتدربون. */
    private static class Art extends JPanel {
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate((getWidth() - 340) / 2, (getHeight() - 300) / 2);
            g.setColor(Color.WHITE);
            g.fillRect(40, 62, 260, 150);
            g.setColor(Ui.TEAL);
            g.setStroke(new BasicStroke(4));
            g.drawRect(40, 62, 260, 150);
            for (int y = 106; y <= 182; y += 37) {
                g.drawPolyline(new int[]{66, 74, 89}, new int[]{y, y + 8, y - 8}, 3);
                g.drawLine(108, y, 260, y);
            }
            g.fillPolygon(new int[]{170, 236, 170, 104}, new int[]{14, 38, 62, 38}, 4);
            int[] x = {90, 170, 250};
            for (int i = 0; i < 3; i++) {
                g.setColor(i == 1 ? new Color(0xD99A2B) : Ui.TEAL);
                g.fillOval(x[i] - 15, 223, 30, 30);
                g.fillArc(x[i] - 28, 260, 56, 60, 0, 180);
            }
            g.dispose();
        }

        Art() { setBackground(Ui.LIGHT); }
    }
}
