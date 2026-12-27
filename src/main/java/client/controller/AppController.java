package client.controller;

import client.view.*;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class AppController implements Shell {
    private final TrainingGateway gateway;
    private final JFrame frame = new JFrame("نظام التسجيل في الدورات وورش العمل");
    private final LoginView login = new LoginView(this::signIn);
    private MainView main;

    public AppController(TrainingGateway gateway) { this.gateway = gateway; }

    public void start() {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(920, 620);
        frame.setLocationRelativeTo(null);
        frame.getGlassPane().addMouseListener(new java.awt.event.MouseAdapter() {});
        show(login);
        frame.setVisible(true);
    }

    private void show(JPanel view) {
        frame.setContentPane(view);
        view.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        frame.revalidate();
        frame.repaint();
    }

    private void signIn(String email, String password) {
        if (email.isEmpty() || password.isEmpty()) {
            Ui.dialog(frame, Ui.RED, "بيانات ناقصة", "أدخل البريد وكلمة المرور.", "حسناً");
            return;
        }
        run(() -> gateway.login(email, password), this::open);
    }

    private void open(TrainingGateway.Account me) {
        login.clear();
        main = new MainView(me.role(), me.fullName(), () -> act(gateway::logout, () -> show(login)));
        switch (me.role()) {
            case STUDENT -> {
                main.addPage("courses", "الدورات", new CourseView(this));
                main.addPage("mine", "تسجيلاتي", new EnrollmentView(this));
            }
            case TRAINER -> {
                main.addPage("courses", "دوراتي", new CourseListView(this, me.id(), c -> {}));
                main.addPage("roster", "الطلاب والدرجات", new RosterView(this, me.id()));
            }
            case ADMIN -> {
                CourseFormView form = new CourseFormView(this);
                main.addPage("courses", "إدارة الدورات", new CourseListView(this, 0, c -> {
                    form.edit(c);
                    main.open("form");
                }));
                main.addPage("form", "دورة جديدة", form);
                main.addPage("roster", "الطلاب المسجلون", new RosterView(this, 0));
                main.addPage("users", "المستخدمون والصلاحيات", new AdminUsersView(this));
            }
        }
        show(main);
        main.open("courses");
    }

    public TrainingGateway gateway() { return gateway; }

    public void go(String page) { main.open(page); }

    /** ينفذ الطلب في الخلفية ثم يعرض النتيجة على خيط Swing. */
    public <T> void run(Callable<T> task, Consumer<T> onSuccess) {
        frame.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        frame.getGlassPane().setVisible(true); // يمنع تكرار الضغط أثناء الانتظار
        new SwingWorker<T, Void>() {
            protected T doInBackground() throws Exception { return task.call(); }

            protected void done() {
                frame.getGlassPane().setVisible(false);
                frame.setCursor(Cursor.getDefaultCursor());
                try {
                    onSuccess.accept(get());
                } catch (ExecutionException e) {
                    fail(e.getCause(), () -> AppController.this.run(task, onSuccess));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void fail(Throwable error, Runnable retry) {
        if (error instanceof AppException a) {
            Color color = a.sessionExpired || a.title.equals("تعذر الدخول") ? Ui.RED : Ui.TEAL;
            Ui.dialog(frame, color, a.title, a.getMessage(), "حسناً");
            if (a.sessionExpired) show(login);
        } else if (error instanceof IOException) {
            if (Ui.dialog(frame, Ui.RED, "تعذر الاتصال", "لا يمكن الوصول إلى الخادم.", "أعد المحاولة", "إغلاق")) retry.run();
        } else {
            error.printStackTrace();
            Ui.dialog(frame, Ui.RED, "خطأ", "حدث خطأ غير متوقع.", "حسناً");
        }
    }
}
