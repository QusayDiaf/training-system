package client.view;

import javax.swing.*;
import java.awt.*;
import java.util.function.BiConsumer;
import static client.view.Ui.*;

public class LoginView extends JPanel {
    private final JTextField email = new JTextField();
    private final JPasswordField password = new JPasswordField();

    private final CardLayout cards = new CardLayout();
    private final JPanel forms = panel(cards);
    private final RegisterView register;
    private final JLabel heading = label("تسجيل الدخول",30,INK,true);
    private final JLabel notice = label("بوابة " + BRAND,14,BRONZE,true);
    private boolean creating;
    private final JButton signIn = button("تسجيل الدخول",false,() -> { if (creating) switchMode(false); });
    private final JButton signUp = button("إنشاء حساب",false,() -> { if (!creating) switchMode(true); });

    public LoginView(Shell app, BiConsumer<String,String> onLogin, boolean demo) {
        super(new GridLayout(1,2));
        setBackground(Color.WHITE);
        setBorder(pad(16,16,16,16));
        var art = Artwork.story();
        art.setBorder(pad(34,38,42,38));
        var brand = label(BRAND,26,INK,true);
        brand.setIcon(Artwork.icon("logo",48,GOLD));
        brand.setIconTextGap(10);
        art.add(brand,BorderLayout.NORTH);
        var title = label("الدورات وورش العمل",30,INK,true);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        var meta = label("التسجيل   /   الجداول   /   النتائج",15,BRONZE,false);
        meta.setHorizontalAlignment(SwingConstants.CENTER);
        art.add(stack(12,title,meta),BorderLayout.SOUTH);
        add(art);

        var form = new JPanel(new GridBagLayout());
        form.setBackground(Color.WHITE);
        Runnable send = () -> onLogin.accept(email.getText().strip(),new String(password.getPassword()));
        email.addActionListener(e -> password.requestFocusInWindow());
        password.addActionListener(e -> send.run());
        email.putClientProperty("JTextField.placeholderText","name@example.com");
        email.putClientProperty("JTextField.leadingIcon",Artwork.icon("mail",18,MUTED));
        password.putClientProperty("JTextField.leadingIcon",Artwork.icon("lock",18,MUTED));
        email.setPreferredSize(new Dimension(0,50));
        password.setPreferredSize(new Dimension(0,50));
        var tabs = card(new GridLayout(1,2,4,0),5);
        tabs.setBackground(BEIGE);
        tabs.add(signIn);
        tabs.add(signUp);
        var head = stack(9,notice,heading);
        JButton enter = iconButton("left","دخول",true,send);
        enter.setPreferredSize(new Dimension(0,52));
        var inputs = stack(18,field("البريد الإلكتروني",email),field("كلمة المرور",password),enter);
        var samples = panel(new GridLayout(1,3,8,0));
        String[] addresses = {"student","trainer","admin"};
        String[] names = {"طالب","مدرّب","مشرف"};
        for(int i = 0; i < names.length; i++) {
            String address = addresses[i] + "@test.ly";
            var b = button(names[i],false,() -> {
                email.setText(address);
                password.setText("1234");
                send.run();
            });
            paintButton(b,BEIGE,INK);
            samples.add(b);
        }
        var demoBox = stack(12,note("حسابات التجربة"),samples);
        demoBox.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,GRID),
                pad(18,0,0,0)));
        demoBox.setVisible(demo);
        var loginForm = panel(new BorderLayout());
        loginForm.add(stack(26,inputs,demoBox),BorderLayout.NORTH);
        register = new RegisterView(app,this::created,demo);
        forms.add(loginForm,"login");
        forms.add(register,"register");
        switchMode(false);
        var fields = stack(18,head,tabs,forms);
        fields.setPreferredSize(new Dimension(392,fields.getPreferredSize().height));
        form.add(fields);
        add(form);
    }

    public void applyComponentOrientation(ComponentOrientation orientation) {
        super.applyComponentOrientation(orientation);
        email.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        password.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
    }

    private void switchMode(boolean creating) {
        password.setText("");
        register.clear();
        notice.setText("بوابة " + BRAND);
        heading.setText(creating ? "حساب طالب جديد" : "تسجيل الدخول");
        paintButton(signIn,creating ? BEIGE : Color.WHITE,creating ? MUTED : INK);
        paintButton(signUp,creating ? Color.WHITE : BEIGE,creating ? INK : MUTED);
        this.creating = creating;
        cards.show(forms,creating ? "register" : "login");
        if (creating) register.focusName();
        else email.requestFocusInWindow();
    }

    private void created(String address) {
        switchMode(false);
        email.setText(address);
        notice.setText("تم إنشاء حسابك. أدخل كلمة المرور للدخول.");
        password.requestFocusInWindow();
    }

    public void clear() {
        email.setText("");
        switchMode(false);
    }
}
