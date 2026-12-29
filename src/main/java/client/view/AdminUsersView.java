package client.view;

import client.controller.TrainingGateway.*;
import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;
import static client.view.Ui.*;

public class AdminUsersView extends Page {
    private final JPanel body = panel(new BorderLayout());
    private final JPanel box = card(new BorderLayout(0,14),16);
    private final JTextField search = search("ابحث بالاسم أو البريد الإلكتروني",this::fill);
    private final DataTable table = new DataTable("الاسم","البريد الإلكتروني","الصفات");
    private final JButton edit = button("تعديل الصلاحيات",true,this::edit);
    private List<Account> users = List.of(),shown = List.of();

    public AdminUsersView(Shell app,long myId) {
        super(app,"المستخدمون والصلاحيات","يمكن للحساب أن يجمع أكثر من صفة");
        refreshButton();
        var create = row(iconButton("plus","تسجيل طالب",true,() -> create(Role.STUDENT)),
                iconButton("plus","تسجيل مدرّب",false,() -> create(Role.TRAINER)));
        box.add(split(search,create),BorderLayout.NORTH);
        table.widths(180,240,190);
        box.add(table);
        edit.setEnabled(false);
        table.onSelect(() -> edit.setEnabled(table.index() >= 0 && shown.get(table.index()).id() != myId));
        box.add(row(edit,note("لا يمكنك تعديل صلاحيات حسابك")),BorderLayout.SOUTH);
        body.add(box);
        add(body);
    }

    public void reload() { showUsers(null); }

    private void showUsers(String createdEmail) {
        body.removeAll();
        body.add(box);
        body.revalidate();
        body.repaint();
        app.run(() -> app.gateway().users(),list -> {
            users = list;
            fill();
            if (createdEmail != null) {
                for (int i=0; i<shown.size(); i++)
                    if (shown.get(i).email().equalsIgnoreCase(createdEmail)) table.select(i);
            }
        });
    }

    private void create(Role role) {
        var form = new RegisterView(app,email -> {
            search.setText("");
            showUsers(email);
        },role);
        var sheet = card(new BorderLayout(0,12),18);
        sheet.add(split(title(role == Role.TRAINER ? "تسجيل مدرّب جديد" : "تسجيل طالب جديد"),
                button("إلغاء",false,this::reload)),BorderLayout.NORTH);
        sheet.add(form);
        sheet.setPreferredSize(new Dimension(440,sheet.getPreferredSize().height));
        var center = panel(new GridBagLayout());
        center.add(sheet);
        body.removeAll();
        body.add(vertical(center));
        body.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        body.revalidate();
        body.repaint();
        form.focusName();
    }

    private void fill() {
        String q = search.getText().strip().toLowerCase(Locale.ROOT);
        shown = users.stream().filter(u -> (u.fullName()+" "+u.email()).toLowerCase(Locale.ROOT).contains(q)).toList();
        table.fill(shown.stream().map(u -> new Object[]{u.fullName(),u.email(),
                u.roles().stream().map(Labels::role).collect(Collectors.joining("، "))}).toList(),"لا يوجد مستخدم مطابق");
    }

    private void edit() {
        var user = shown.get(table.index());
        var roles = user.roles();
        var options = panel(new GridLayout(1,3,8,0));
        for (var role : Role.values()) {
            var option = new JCheckBox(Labels.role(role),roles.contains(role));
            option.setOpaque(false);
            option.addActionListener(e -> {
                if (option.isSelected()) roles.add(role);
                else roles.remove(role);
            });
            options.add(option);
        }
        if (!prompt(this,"تعديل الصلاحيات",stack(14,title(user.fullName()),note(user.email()),options),
                "حفظ الصلاحيات","إلغاء") || roles.equals(user.roles())) return;
        if (roles.isEmpty()) {
            dialog(this,DANGER,"صلاحيات ناقصة","اختر صفة واحدة على الأقل.","حسناً");
            return;
        }
        if (confirm(this,"تأكيد التغيير","تطبيق الصلاحيات الجديدة على حساب " + user.fullName() + "؟ سيحتاج المستخدم لتسجيل الدخول مجدداً."))
            app.act(() -> app.gateway().changeRoles(user.id(),roles),this::reload);
    }
}
