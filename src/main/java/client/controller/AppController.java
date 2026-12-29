package client.controller;

import client.controller.TrainingGateway.*;
import client.view.*;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class AppController implements Shell {
    private final TrainingGateway gateway;
    private final JFrame frame = new JFrame(Ui.BRAND + "  |  الدورات وورش العمل");
    private final LoginView login;
    private MainView main;
    private boolean busy;

    public AppController(TrainingGateway gateway) {
        this.gateway = gateway;
        login = new LoginView(this,this::signIn);
        var icon = Ui.class.getResource("/kairos.png");
        if (icon != null) frame.setIconImage(new ImageIcon(icon).getImage());
    }

    public void start() {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        Dimension screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().getSize();
        frame.setMinimumSize(new Dimension(Math.min(960,screen.width),Math.min(650,screen.height)));
        frame.setSize(Math.min(1220,screen.width),Math.min(820,screen.height));
        frame.setLocationRelativeTo(null);
        var glass = new JPanel(new BorderLayout());
        glass.setOpaque(false);
        glass.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        glass.addMouseListener(new java.awt.event.MouseAdapter() {});
        var progress = new JProgressBar();
        progress.setIndeterminate(true);
        glass.add(progress,BorderLayout.NORTH);
        frame.setGlassPane(glass);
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
        if (email.isBlank() || password.isEmpty()) {
            Ui.dialog(frame,Ui.DANGER,"بيانات ناقصة","أدخل البريد وكلمة المرور.","حسناً");
            return;
        }
        run(() -> gateway.login(email,password),me -> {
            login.clear();
            if (me.roles().isEmpty()) {
                Ui.dialog(frame,Ui.DANGER,"حساب بلا صلاحيات","تواصل مع المشرف لتفعيل حسابك.","حسناً");
                act(gateway::logout,this::reset);
                return;
            }
            open(me,me.roles().iterator().next());
        });
    }

    private void reset() {
        main = null;
        login.clear();
        show(login);
    }

    private void open(Account me, Role role) {
        main = new MainView(me,role,next -> open(me,next),() -> act(gateway::logout,this::reset));
        main.addPage("home","الرئيسية",new DashboardView(this,me,role));
        if (role == Role.STUDENT) {
            main.addPage("courses","استكشف الدورات",new CourseView(this));
            main.addPage("mine","تسجيلاتي ودرجاتي",new EnrollmentView(this));
        } else {
            boolean admin = role == Role.ADMIN;
            long teacherId = admin ? 0 : me.instructorId();
            RosterView roster = new RosterView(this,teacherId,me.studentId());
            CourseFormView form = admin ? new CourseFormView(this) : null;
            main.addPage("courses",admin ? "إدارة الدورات" : "دوراتي",new CourseListView(this,teacherId,
                    c -> { roster.select(c.id()); go("roster"); },
                    admin ? c -> { form.edit(c); go("form"); } : null));
            main.addPage("roster",admin ? "سجل الطلاب" : "الطلاب والدرجات",roster);
            if (admin) {
                main.addPage("form",null,form);
                main.addPage("users","المستخدمون",new AdminUsersView(this,me.id()));
            }
        }
        main.addPage("schedule","جدول الدورات",new ScheduleView(this,me,role));
        show(main);
        go("home");
    }

    public TrainingGateway gateway() { return gateway; }
    public void go(String page) { if (!busy) main.open(page); }

    public <T> void run(Callable<T> task, Consumer<T> onSuccess) {
        if (busy) return;
        busy = true;
        frame.getGlassPane().setVisible(true);
        var focus = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        KeyEventDispatcher block = e -> SwingUtilities.getWindowAncestor(e.getComponent()) == frame;
        focus.addKeyEventDispatcher(block);
        new SwingWorker<T,Void>() {
            protected T doInBackground() throws Exception { return task.call(); }
            protected void done() {
                busy = false;
                focus.removeKeyEventDispatcher(block);
                frame.getGlassPane().setVisible(false);
                try {
                    onSuccess.accept(get());
                } catch (ExecutionException e) {
                    fail(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void fail(Throwable error) {
        if (error instanceof AppException a) {
            Ui.dialog(frame,Ui.DANGER,a.title,a.getMessage(),"حسناً");
            if (a.sessionExpired) reset();
        } else if (error instanceof IOException) {
            Ui.dialog(frame,Ui.DANGER,"تعذّر الاتصال","تأكد من تشغيل خادم كايروس وتطابق منفذ الاتصال.","حسناً");
        } else {
            error.printStackTrace();
            Ui.dialog(frame,Ui.DANGER,"خطأ","حدث خطأ غير متوقع.","حسناً");
        }
    }
}
