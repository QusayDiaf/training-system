package desktop;

import client.controller.AppController;
import client.network.ServerConnection;
import client.view.Ui;
import server.Setup;
import server.database.DatabaseConnection;
import server.network.Server;
import server.network.Services;
import shared.protocol.Endpoint;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.*;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.ExecutionException;

/** One desktop process, a private loopback listener, and the shared MySQL schema. */
public final class DesktopMain {
    private final JFrame frame = new JFrame("كايروس");
    private final JLabel status = new JLabel("جاري الاتصال بقاعدة البيانات…",SwingConstants.CENTER);
    private final JTextField host = new JTextField("127.0.0.1",22);
    private final JTextField user = new JTextField(22);
    private final JPasswordField password = new JPasswordField(22);
    private final JTextField port = new JTextField("3306",6);
    private final JButton connect = new JButton("اتصال");
    private final JCheckBox remember = new JCheckBox("حفظ الإعدادات على هذا الجهاز");
    private final JPanel options = new JPanel(new GridLayout(0,1,0,7));
    private final Path settings = Path.of(System.getProperty("user.home"),".kairos","mysql.properties");

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            new DesktopMain().start();
        });
    }

    private void start() {
        var content = new JPanel(new BorderLayout(0,14));
        content.setBorder(BorderFactory.createEmptyBorder(28,32,28,32));
        var brand = new JLabel("كايروس",SwingConstants.CENTER);
        brand.setFont(brand.getFont().deriveFont(Font.BOLD,28f));
        brand.setForeground(new Color(0x805A20));
        var header = new JPanel(new GridLayout(0,1,0,6));
        header.add(brand);
        header.add(new JLabel(DatabaseConnection.CATALOG,SwingConstants.CENTER));
        header.add(status);
        content.add(header,BorderLayout.NORTH);
        options.add(new JLabel("عنوان خادم MySQL"));
        options.add(host);
        options.add(new JLabel("منفذ MySQL"));
        options.add(port);
        options.add(new JLabel("اسم مستخدم MySQL"));
        options.add(user);
        options.add(new JLabel("كلمة مرور MySQL"));
        options.add(password);
        remember.setToolTipText("تُحفظ في ملف محلي داخل مجلد المستخدم");
        options.add(remember);
        connect.setBackground(new Color(0xE9C572));
        connect.addActionListener(e -> connect(null));
        options.add(connect);
        options.setVisible(false);
        content.add(options);
        var icon = Ui.class.getResource("/kairos.png");
        if (icon != null) frame.setIconImage(new ImageIcon(icon).getImage());
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setContentPane(content);
        frame.getRootPane().setDefaultButton(connect);
        frame.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        for (var field : new JTextField[]{host,user,password,port}) field.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        resize();
        frame.setVisible(true);
        if (Boolean.getBoolean("kairos.clientOnly") || "client".equals(System.getenv("KAIROS_MODE"))) {
            launch(new ServerConnection(Endpoint.port()));
            return;
        }
        var config = new Properties();
        try {
            if (Files.isRegularFile(settings)) try (var in = Files.newInputStream(settings)) { config.load(in); }
        } catch (IOException e) {
            showSettings("تعذّرت قراءة الإعدادات. أدخل بيانات الاتصال.");
            return;
        }
        host.setText(config.getProperty("host","127.0.0.1"));
        user.setText(System.getenv().getOrDefault("TRAINING_DB_USER",config.getProperty("user","")));
        password.setText(System.getenv().getOrDefault("TRAINING_DB_PASSWORD",config.getProperty("password","")));
        port.setText(config.getProperty("port","3306"));
        if (user.getText().isBlank()) showSettings("أدخل بيانات MySQL لربط كايروس بالقاعدة.");
        else connect(System.getenv("TRAINING_DB_URL"));
    }

    private void resize() {
        frame.pack();
        frame.setSize(Math.max(460,frame.getWidth()),frame.getHeight());
        frame.setLocationRelativeTo(null);
    }

    private void showSettings(String message) {
        status.setText(message);
        options.setVisible(true);
        connect.setEnabled(true);
        resize();
        user.requestFocusInWindow();
    }

    private void connect(String override) {
        if (!connect.isEnabled()) return;
        int number;
        try {
            number = Integer.parseInt(port.getText().strip());
            if (number < 1 || number > 65535 || user.getText().isBlank()) throw new NumberFormatException();
        } catch (NumberFormatException invalid) {
            showSettings("تحقّق من اسم المستخدم ورقم المنفذ.");
            return;
        }
        String address = host.getText().strip();
        if (override == null && (address.length() > 253 || !address.matches("[a-zA-Z0-9][a-zA-Z0-9.-]*"))) {
            showSettings("أدخل عنوان الخادم أو اسم النطاق فقط.");
            return;
        }
        boolean local = "127.0.0.1".equals(address) || "localhost".equalsIgnoreCase(address);
        String url = override == null ? "jdbc:mysql://"+address+":"+number+"/"+DatabaseConnection.CATALOG+
                "?connectTimeout=5000&socketTimeout=30000"+(local ? "&createDatabaseIfNotExist=true" : "&sslMode=VERIFY_IDENTITY") : override;
        var config = new Properties();
        config.setProperty("user",user.getText().strip());
        config.setProperty("host",address);
        config.setProperty("port",Integer.toString(number));
        char[] secret = password.getPassword();
        config.setProperty("password",new String(secret));
        Arrays.fill(secret,'\0');
        boolean save = remember.isSelected() && override == null;
        connect.setEnabled(false);
        options.setVisible(false);
        status.setText("جاري الاتصال بقاعدة البيانات…");
        resize();
        new SwingWorker<Integer,Void>() {
            protected Integer doInBackground() throws Exception {
                var db = new DatabaseConnection(url,config.getProperty("user"),config.getProperty("password"));
                Setup.prepare(db);
                var services = Services.start(db);
                if (save) saveConfig(config);
                var listener = new ServerSocket(0,32,InetAddress.getByName("127.0.0.1"));
                Thread.ofPlatform().name("Kairos-Server").daemon().start(() -> {
                    try (listener) { Server.serve(listener,services); }
                    catch (IOException stopped) {
                        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,"توقف الاتصال. أعد فتح كايروس."));
                    }
                });
                return listener.getLocalPort();
            }

            protected void done() {
                try {
                    launch(new ServerConnection(get()));
                } catch (ExecutionException ex) {
                    showSettings(message(ex.getCause()));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showSettings("توقف الاتصال. حاول مرة أخرى.");
                }
            }
        }.execute();
    }

    private void launch(ServerConnection connection) {
        password.setText("");
        new AppController(connection).start();
        frame.dispose();
    }

    private void saveConfig(Properties config) throws IOException {
        Files.createDirectories(settings.getParent());
        var temp = Files.createTempFile(settings.getParent(),"mysql-",".tmp");
        try {
            try (var out = Files.newOutputStream(temp)) { config.store(out,"Kairos local MySQL"); }
            Files.move(temp,settings,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static String message(Throwable error) {
        if (error instanceof IOException) return "تعذّر حفظ الإعدادات أو بدء الخدمة المحلية.";
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) return switch (sql.getErrorCode()) {
                case 1045,1044,1142 -> "راجع اسم مستخدم MySQL وكلمة المرور والصلاحيات.";
                case 1049 -> "القاعدة غير موجودة. أنشئ training_system_simple أولاً.";
                case 1054,1146 -> "هيكل القاعدة قديم. راجع أسماء الأعمدة والجداول.";
                default -> "تعذّر فتح القاعدة. تحقق من تشغيل MySQL والمنفذ والجداول.";
            };
        }
        return "تعذّر إعداد كايروس. تحقق من إعدادات الاتصال.";
    }


}
