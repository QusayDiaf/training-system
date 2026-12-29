package client.view;

import shared.dto.StudentRegistration;
import client.controller.TrainingGateway.Role;
import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.function.Consumer;
import static client.view.Ui.*;

final class RegisterView extends JPanel {
    private final JTextField firstName = new JTextField(), lastName = new JTextField(), email = new JTextField();
    private final JPasswordField password = new JPasswordField(), confirm = new JPasswordField();
    private final JLabel feedback = label("",13,DANGER,true);
    private final Role staffChoice;
    private final Shell app;
    private final Consumer<String> onCreated;

    RegisterView(Shell app, Consumer<String> onCreated, Role staffChoice) {
        super(new BorderLayout());
        this.app = app;
        this.staffChoice = staffChoice;
        this.onCreated = onCreated;
        setOpaque(false);
        var names = panel(new GridLayout(1,2,12,0));
        names.add(field("الاسم الأول",firstName));
        names.add(field("اسم العائلة",lastName));
        email.putClientProperty("JTextField.placeholderText","name@example.com");
        email.putClientProperty("JTextField.leadingIcon",Artwork.icon("mail",17,MUTED));
        for (var input : new JPasswordField[]{password,confirm})
            input.putClientProperty("JTextField.leadingIcon",Artwork.icon("lock",17,MUTED));
        var submit = iconButton("plus",staffChoice == Role.TRAINER ? "إنشاء حساب المدرّب" : "إنشاء حساب الطالب",true,this::submit);
        submit.setPreferredSize(new Dimension(0,46));
        feedback.setPreferredSize(new Dimension(0,20));
        var hint = label(staffChoice != null ? "يمكن للمستخدم تسجيل الدخول بالبريد وكلمة المرور." : "يُنشأ الحساب بصفة طالب. يضيف المشرف أي صفة أخرى.",13,MUTED,false);
        hint.setHorizontalAlignment(SwingConstants.CENTER);
        add(stack(12,names,field("البريد الإلكتروني",email),
                field("كلمة المرور  (8 أحرف على الأقل)",password),field("تأكيد كلمة المرور",confirm),
                feedback,submit,hint),BorderLayout.NORTH);
        firstName.addActionListener(e -> lastName.requestFocusInWindow());
        lastName.addActionListener(e -> email.requestFocusInWindow());
        email.addActionListener(e -> password.requestFocusInWindow());
        password.addActionListener(e -> confirm.requestFocusInWindow());
        confirm.addActionListener(e -> submit());
    }

    private void submit() {
        var data = new StudentRegistration(firstName.getText(),lastName.getText(),email.getText());
        char[] secret = password.getPassword();
        char[] repeat = confirm.getPassword();
        try {
            data.validate(secret);
            if (!Arrays.equals(secret,repeat)) {
                feedback.setText("كلمتا المرور غير متطابقتين.");
                confirm.requestFocusInWindow();
                confirm.selectAll();
                return;
            }
            feedback.setText("");
            char[] copy = secret.clone();
            app.act(() -> {
                try {
                    if (staffChoice == null) app.gateway().registerStudent(data,copy);
                    else app.gateway().createAccount(data,copy,staffChoice);
                } finally {
                    Arrays.fill(copy,'\0');
                }
            },() -> onCreated.accept(data.email()));
        } catch (IllegalArgumentException ex) {
            feedback.setText(ex.getMessage());
        } finally {
            Arrays.fill(secret,'\0');
            Arrays.fill(repeat,'\0');
        }
    }

    public void applyComponentOrientation(ComponentOrientation orientation) {
        super.applyComponentOrientation(orientation);
        email.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        password.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        confirm.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
    }

    @Override public void addNotify() {
        super.addNotify();
        SwingUtilities.invokeLater(() -> { if (isShowing()) focusName(); });
    }

    void focusName() { firstName.requestFocusInWindow(); }

    void clear() {
        for (var input : new JTextField[]{firstName,lastName,email,password,confirm}) input.setText("");
        feedback.setText("");
    }
}
