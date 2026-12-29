package client.view;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatSystemProperties;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

public final class Ui {
    public static final String BRAND = "كايروس";
    static final Color INK = new Color(0x342A1D), MUTED = new Color(0x746553), BG = new Color(0xFCFAF6),
            GRID = new Color(0xEAE2D5), BEIGE = new Color(0xF7F1E6), CHAMPAGNE = new Color(0xF6E8C7),
            BRONZE = new Color(0x805A20), PRIMARY = new Color(0xE9C572), GOLD = new Color(0xBD8D35),
            SAND = new Color(0xF0E3CA), LATTE = new Color(0xF3E8DC), CREAM = new Color(0xFFF6E2);
    public static final Color SUCCESS = new Color(0x614617), WAITING = new Color(0x86591C), DANGER = new Color(0x854328);

    private Ui() {}

    private static Font academyFont() {
        var environment = GraphicsEnvironment.getLocalGraphicsEnvironment();
        for (String weight : List.of("Regular","Bold")) {
            try (var file = Ui.class.getResourceAsStream("/fonts/Almarai-" + weight + ".ttf")) {
                if (file == null) return new Font(Font.SANS_SERIF,Font.PLAIN,14);
                environment.registerFont(Font.createFont(Font.TRUETYPE_FONT,file));
            } catch (java.io.IOException | FontFormatException e) {
                return new Font(Font.SANS_SERIF,Font.PLAIN,14);
            }
        }
        return new Font("Almarai",Font.PLAIN,14);
    }

    public static void install() {
        // This client uses standard Swing windows and needs no native FlatLaf extensions.
        System.getProperties().putIfAbsent(FlatSystemProperties.USE_NATIVE_LIBRARY, "false");
        var theme = new FlatLightLaf();
        theme.setExtraDefaults(Map.of(
                "@accentColor", hex(GOLD),
                "@selectionBackground", hex(CHAMPAGNE),
                "@selectionForeground", hex(INK),
                "@foreground", hex(INK),
                "@background", hex(BG)));
        FlatLightLaf.setup(theme);
        // Grayscale smoothing avoids coloured fringes on fine Arabic letterforms.
        UIManager.put(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for (String control : List.of("TextField","PasswordField","TextArea","ComboBox","List","Table","MenuItem")) {
            UIManager.put(control + ".selectionBackground", CHAMPAGNE);
            UIManager.put(control + ".selectionForeground", INK);
            UIManager.put(control + ".foreground", INK);
        }
        UIManager.put("ProgressBar.foreground",GOLD);
        UIManager.put("ProgressBar.background",BEIGE);
        UIManager.put("Button.default.background",PRIMARY);
        UIManager.put("Button.default.foreground",INK);
        UIManager.put("CheckBox.icon.checkmarkColor",INK);
        UIManager.put("ToolTip.background",BEIGE);
        UIManager.put("ToolTip.foreground",INK);
        UIManager.put("defaultFont", academyFont());
        UIManager.put("Component.arc", 18);
        UIManager.put("Component.accentColor", GOLD);
        UIManager.put("ComboBox.padding",new Insets(9,10,9,10));
        UIManager.put("TableHeader.separatorColor",GRID);
        UIManager.put("TableHeader.bottomSeparatorColor",GRID);
        UIManager.put("CheckBox.icon.selectedBackground",PRIMARY);
        UIManager.put("CheckBox.icon.selectedBorderColor",GOLD);
        UIManager.put("Button.arc", 16);
        UIManager.put("TextComponent.arc", 16);
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("Component.focusColor", CHAMPAGNE);
        UIManager.put("Component.focusedBorderColor", GOLD);
        UIManager.put("Component.borderColor", new Color(0xDFD4C3));
        UIManager.put("Component.minimumHeight", 40);
        UIManager.put("ScrollBar.width", 9);
        UIManager.put("ScrollBar.thumbArc", 9);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Panel.background", BG);
        UIManager.put("Button.minimumWidth", 0);
        UIManager.put("Button.focusedBackground", Color.WHITE);
        UIManager.put("TextField.margin", new Insets(9,12,9,12));
        UIManager.put("PasswordField.margin", new Insets(9,12,9,12));
        UIManager.put("PasswordField.showRevealButton", true);
    }

    static EmptyBorder pad(int top, int left, int bottom, int right) {
        return new EmptyBorder(top,left,bottom,right);
    }

    static JPanel panel(LayoutManager layout) {
        var p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    static JPanel card(LayoutManager layout, int padding) {
        JPanel p = new JPanel(layout) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth()-1, h = getHeight()-1;
                g.setColor(getBackground());
                g.fillRoundRect(0,0,w,h,32,32);
                g.setColor(GRID);
                g.drawRoundRect(0,0,w,h,32,32);
                g.dispose();
            }
        };
        p.setOpaque(false);
        p.setBackground(Color.WHITE);
        p.setBorder(pad(padding,padding,padding,padding));
        return p;
    }

    static JLabel symbol(String icon, Color color, int size) {
        var l = new JLabel(Artwork.icon(icon,size/2,color)) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(getBackground());
                g.fillRoundRect((getWidth()-size)/2,(getHeight()-size)/2,size,size,24,24);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        l.setPreferredSize(new Dimension(size,size));
        l.setHorizontalAlignment(SwingConstants.CENTER);
        l.setBackground(tint(color));
        return l;
    }

    static Color tint(Color color) {
        if (color.equals(BRONZE)) return SAND;
        if (color.equals(WAITING)) return CREAM;
        if (color.equals(DANGER)) return LATTE;
        return CHAMPAGNE;
    }

    static JLabel label(String text, int size, Color color, boolean bold) {
        var l = new JLabel();
        l.putClientProperty("html.disable",true);
        l.setText(text);
        l.setFont(l.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        l.setForeground(color);
        return l;
    }

    static JLabel title(String text) { return label(text,18,INK,true); }
    static JLabel note(String text) { return label(text,14,MUTED,false); }

    static JLabel chip(String text, Color color) {
        var l = new JLabel(text) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(getBackground());
                g.fillRoundRect(0,0,getWidth(),getHeight(),getHeight(),getHeight());
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        l.setFont(l.getFont().deriveFont(Font.BOLD,13f));
        l.setForeground(color);
        l.setBorder(pad(4,10,4,10));
        l.setBackground(tint(color));
        l.setOpaque(false);
        return l;
    }

    static JButton button(String text, boolean primary, Runnable action) {
        JButton b = new JButton();
        b.putClientProperty("html.disable",true);
        b.setText(text);
        b.setFont(b.getFont().deriveFont(Font.BOLD,14f));
        b.setMargin(new Insets(9,15,9,15));
        paintButton(b,primary ? PRIMARY : Color.WHITE,primary ? INK : BRONZE);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> action.run());
        return b;
    }

    static String hex(Color color) {
        return String.format("#%06x",color.getRGB() & 0xffffff);
    }

    static void paintButton(JButton b, Color background, Color foreground) {
        b.setBackground(background);
        b.setForeground(foreground);
        Color hover = background.equals(PRIMARY) ? new Color(0xE3B961) : CHAMPAGNE;
        Color pressed = background.equals(PRIMARY) ? new Color(0xDBAC4E) : PRIMARY;
        if (background.equals(LATTE)) {
            hover = new Color(0xEFDBC3);
            pressed = new Color(0xE2C4A4);
        }
        b.putClientProperty("FlatLaf.style","borderWidth: 0; hoverBackground: " + hex(hover)
                + "; focusedBackground: " + hex(background) + "; pressedBackground: " + hex(pressed));
    }

    static JButton iconButton(String icon, String text, boolean primary, Runnable action) {
        JButton b = button(text,primary,action);
        b.setIcon(Artwork.icon(icon,18,null));
        b.setIconTextGap(8);
        return b;
    }

    static JPanel row(JComponent... items) {
        var p = panel(new FlowLayout(FlowLayout.LEADING,6,0));
        for (var c : items) p.add(c);
        return p;
    }

    static JPanel split(JComponent center, JComponent trailing) {
        var p = panel(new BorderLayout(12,0));
        p.add(center);
        p.add(trailing,BorderLayout.LINE_END);
        return p;
    }

    static JPanel stack(int gap, JComponent... items) {
        var p = panel(new GridBagLayout());
        var c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        for (var item : items) {
            p.add(item,c);
            c.insets = new Insets(gap,0,0,0);
        }
        return p;
    }

    static JPanel field(String text, JComponent input) {
        JLabel label = label(text,14,INK,true);
        label.setLabelFor(input);
        return stack(6,label,input);
    }

    static JTextField search(String hint, Runnable update) {
        var field = new JTextField();
        field.putClientProperty("JTextField.placeholderText", hint);
        field.getAccessibleContext().setAccessibleName(hint);
        field.putClientProperty("JTextField.leadingIcon", Artwork.icon("search",18,MUTED));
        field.putClientProperty("JTextField.showClearButton",true);
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { update.run(); }
            public void removeUpdate(DocumentEvent e) { update.run(); }
            public void changedUpdate(DocumentEvent e) { update.run(); }
        });
        return field;
    }

    static JScrollPane scroll(JComponent body) {
        var pane = new JScrollPane(body);
        pane.setBorder(null);
        pane.setOpaque(false);
        pane.getViewport().setOpaque(false);
        pane.getVerticalScrollBar().setUnitIncrement(22);
        return pane;
    }

    static JScrollPane vertical(JComponent body) {
        class VerticalPanel extends JPanel implements Scrollable {
            VerticalPanel() { super(new BorderLayout()); }
            public boolean getScrollableTracksViewportWidth() { return true; }
            public boolean getScrollableTracksViewportHeight() { return false; }
            public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            public int getScrollableUnitIncrement(Rectangle r,int axis,int direction) { return 22; }
            public int getScrollableBlockIncrement(Rectangle r,int axis,int direction) { return r.height; }
        }
        var host = new VerticalPanel();
        host.setOpaque(false);
        host.add(body,BorderLayout.NORTH);
        return scroll(host);
    }

    static class DataTable extends JPanel {
        private final DefaultTableModel model;
        private final JTable table;
        private final CardLayout layout = new CardLayout();
        private final JLabel empty = note("لا توجد نتائج");

        DataTable(String... columns) {
            setLayout(layout);
            setOpaque(false);
            model = new DefaultTableModel(columns,0) {
                public boolean isCellEditable(int r,int c) { return false; }
            };
            table = new JTable(model);
            table.setRowHeight(52);
            table.setShowHorizontalLines(true);
            table.setGridColor(GRID);
            table.setSelectionBackground(CHAMPAGNE);
            table.putClientProperty("FlatLaf.style","selectionInactiveBackground: " + hex(CHAMPAGNE));
            table.setSelectionForeground(INK);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setFillsViewportHeight(true);
            table.getTableHeader().setReorderingAllowed(false);
            table.getTableHeader().setPreferredSize(new Dimension(0,42));
            table.getTableHeader().setBackground(new Color(0xF8F4ED));
            table.getTableHeader().setForeground(MUTED);
            table.getTableHeader().setFont(table.getFont().deriveFont(Font.BOLD,14f));
            table.setDefaultRenderer(Object.class,new DefaultTableCellRenderer() {
                public Component getTableCellRendererComponent(JTable t,Object value,boolean sel,boolean focus,int r,int c) {
                    putClientProperty("html.disable",true);
                    super.getTableCellRendererComponent(t,value,sel,focus,r,c);
                    setHorizontalAlignment(RIGHT);
                    setBorder(pad(0,10,0,10));
                    setToolTipText(getText().startsWith("<") ? null : getText());
                    setFont(t.getFont().deriveFont(c == 0 ? Font.BOLD : Font.PLAIN));
                    setForeground(sel ? INK : Labels.color(getText()));
                    return this;
                }
            });
            empty.setHorizontalAlignment(SwingConstants.CENTER);
            var scroll = scroll(table);
            scroll.setColumnHeaderView(table.getTableHeader());
            add(scroll,"rows");
            add(empty,"empty");
        }

        void widths(int... widths) {
            for(int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        void fill(List<Object[]> rows,String message) {
            table.clearSelection();
            model.setRowCount(0);
            rows.forEach(model::addRow);
            empty.setText(message);
            layout.show(this,rows.isEmpty() ? "empty" : "rows");
            if (!rows.isEmpty()) table.setRowSelectionInterval(0,0);
        }

        void select(int index) {
            table.setRowSelectionInterval(index,index);
            table.scrollRectToVisible(table.getCellRect(index,0,true));
        }

        int index() { return table.getSelectedRow(); }
        void onSelect(Runnable action) {
            table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) action.run(); });
        }
    }

    static boolean prompt(Component parent, String title, JComponent body, String... buttons) {
        Window owner = parent instanceof Window w ? w : SwingUtilities.getWindowAncestor(parent);
        var d = new JDialog(owner,title,Dialog.ModalityType.APPLICATION_MODAL);
        d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        boolean[] yes = {false};
        var actions = panel(new FlowLayout(FlowLayout.LEADING,6,0));
        for (int i = 0; i < buttons.length; i++) {
            boolean first = i == 0;
            actions.add(button(buttons[i],first,() -> { yes[0] = first; d.dispose(); }));
        }
        var box = new JPanel(new BorderLayout(0,22));
        box.setBackground(Color.WHITE);
        box.setBorder(pad(24,26,24,26));
        box.add(body);
        box.add(actions,BorderLayout.SOUTH);
        d.setContentPane(box);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        d.pack();
        d.setSize(Math.max(400,d.getWidth()),d.getHeight());
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
        return yes[0];
    }

    public static boolean dialog(Component parent, Color color, String title, String text, String... buttons) {
        JTextArea message = new JTextArea(text,0,30);
        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setOpaque(false);
        message.setForeground(INK);
        return prompt(parent,title,stack(12,label(title,20,color,true),message),buttons);
    }

    public static boolean confirm(Component parent, String title, String text) {
        return dialog(parent,INK,title,text,"تأكيد","رجوع");
    }
}
