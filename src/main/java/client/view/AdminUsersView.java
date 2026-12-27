package client.view;

import client.controller.TrainingGateway.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

public class AdminUsersView extends Page {
    private final JTextField search = new JTextField();
    private final DefaultTableModel model = Ui.model("الاسم", "البريد الإلكتروني", "الدور");
    private final JTable table = Ui.table(model);
    private final JRadioButton[] options = new JRadioButton[Role.values().length];
    private final ButtonGroup group = new ButtonGroup();
    private final JPanel box = new JPanel(new BorderLayout());
    private final JLabel header = new JLabel();
    private List<Account> users = List.of(), shown = List.of();

    public AdminUsersView(Shell app) {
        super(app, "المستخدمون والصلاحيات");
        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        search.setToolTipText("ابحث بالاسم أو البريد");
        center.add(Ui.row(new JLabel("بحث"), search), BorderLayout.NORTH);
        search.setColumns(24);
        center.add(new JScrollPane(table));
        add(center);

        header.setOpaque(true);
        header.setBackground(Ui.TEAL);
        header.setForeground(Color.WHITE);
        header.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        JPanel radios = new JPanel(new GridLayout(1, 3, 8, 0));
        radios.setBackground(Color.WHITE);
        box.setBackground(Color.WHITE);
        radios.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        for (Role r : Role.values()) {
            JRadioButton b = new JRadioButton(Labels.role(r));
            b.setBorderPainted(true);
            b.setBackground(Color.WHITE);
            b.setBorder(BorderFactory.createLineBorder(Ui.GRID));
            b.setHorizontalAlignment(SwingConstants.CENTER);
            options[r.ordinal()] = b;
            group.add(b);
            radios.add(b);
        }
        box.setBorder(BorderFactory.createLineBorder(Ui.TEAL, 2));
        box.add(header, BorderLayout.NORTH);
        box.add(radios);
        box.add(Ui.row(Ui.button("حفظ الدور", true, this::save), Ui.button("إلغاء", false, table::clearSelection)),
                BorderLayout.SOUTH);
        box.setVisible(false);
        add(box, BorderLayout.SOUTH);

        table.getSelectionModel().addListSelectionListener(e -> showBox());
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { fill(); }
            public void removeUpdate(DocumentEvent e) { fill(); }
            public void changedUpdate(DocumentEvent e) { fill(); }
        });
    }

    public void reload() { app.run(() -> app.gateway().users(), list -> { users = list; fill(); }); }

    private void fill() {
        String q = search.getText().trim().toLowerCase();
        shown = users.stream().filter(u -> (u.fullName() + " " + u.email()).toLowerCase().contains(q)).toList();
        model.setRowCount(0);
        for (Account u : shown) model.addRow(new Object[]{u.fullName(), u.email(), Labels.role(u.role())});
    }

    private void showBox() {
        int row = table.getSelectedRow();
        box.setVisible(row >= 0 && row < shown.size());
        if (!box.isVisible()) return;
        Account u = shown.get(row);
        header.setText("تغيير الدور: " + u.fullName());
        options[u.role().ordinal()].setSelected(true);
        revalidate();
    }

    private void save() {
        int row = table.getSelectedRow();
        if (row < 0) return;
        Account u = shown.get(row);
        for (Role r : Role.values())
            if (options[r.ordinal()].isSelected() && r != u.role()
                    && Ui.confirm(this, "تأكيد", "تغيير دور " + u.fullName() + " إلى " + Labels.role(r) + "؟"))
                app.act(() -> app.gateway().changeRole(u.id(), r), this::reload);
    }
}
