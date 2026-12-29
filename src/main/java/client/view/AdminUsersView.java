package client.view;

import client.controller.TrainingGateway.*;
import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;
import static client.view.Ui.*;

public class AdminUsersView extends Page {
    private final JTextField search = search("ابحث بالاسم أو البريد الإلكتروني",this::fill);
    private final DataTable table = new DataTable("الاسم","البريد الإلكتروني","الصفات");
    private final JButton edit = button("تعديل الصلاحيات",true,this::edit);
    private List<Account> users = List.of(),shown = List.of();

    public AdminUsersView(Shell app,long myId) {
        super(app,"المستخدمون والصلاحيات","يمكن للحساب أن يجمع أكثر من صفة");
        refreshButton();
        var box = card(new BorderLayout(0,14),16);
        box.add(search,BorderLayout.NORTH);
        table.widths(180,240,190);
        box.add(table);
        edit.setEnabled(false);
        table.onSelect(() -> edit.setEnabled(table.index() >= 0 && shown.get(table.index()).id() != myId));
        box.add(row(edit,note("لا يمكنك تعديل صلاحيات حسابك")),BorderLayout.SOUTH);
        add(box);
    }

    public void reload() { app.run(() -> app.gateway().users(),list -> { users = list; fill(); }); }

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
        if (confirm(this,"تأكيد التغيير","تطبيق الصلاحيات الجديدة على حساب " + user.fullName() + "؟"))
            app.act(() -> app.gateway().changeRoles(user.id(),roles),this::reload);
    }
}
