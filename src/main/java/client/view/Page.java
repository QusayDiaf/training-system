package client.view;

import javax.swing.*;
import java.awt.*;
import static client.view.Ui.*;

public abstract class Page extends JPanel {
    protected final Shell app;
    protected final JLabel heading;
    protected final JPanel tools = row();
    private final JPanel header;

    protected Page(Shell app, String title, String description) {
        super(new BorderLayout(0,16));
        this.app = app;
        setBackground(BG);
        setBorder(pad(18,18,16,18));
        heading = label(title,22,INK,true);
        header = panel(new BorderLayout(12,0));
        header.setBorder(pad(4,0,4,0));
        header.add(description.isBlank() ? heading : stack(6,heading,note(description)));
        header.add(stack(0,tools),BorderLayout.LINE_END);
        add(header,BorderLayout.NORTH);
    }

    void icon(String name) {
        header.add(symbol(name,BRONZE,46),BorderLayout.LINE_START);
    }

    protected void refreshButton() {
        var refresh = iconButton("refresh","تحديث",false,this::reload);
        paintButton(refresh,BEIGE,BRONZE);
        tools.add(refresh);
    }

    public abstract void reload();
}
