package client.view;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;
import static client.view.Ui.*;

/** Resolution-independent artwork shared by the sign-in page, masthead and course covers. */
final class Artwork {
    private Artwork() {}

    private static Graphics2D smooth(Graphics graphics) {
        var g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        return g;
    }

    static Icon icon(String name, int size, Color color) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                var g = smooth(graphics);
                g.translate(x, y);
                g.scale(size / 24d, size / 24d);
                g.setColor(color == null ? c.getForeground() : color);
                switch (name) {
                    case "home" -> {
                        for (int i : new int[]{3, 14}) for (int j : new int[]{3, 14})
                            g.drawRoundRect(i, j, 7, 7, 3, 3);
                    }
                    case "courses" -> {
                        line(g, 12,6, 7,4, 2,4, 2,18, 7,18, 12,20, 17,18, 22,18, 22,4, 17,4, 12,6, 12,20);
                    }
                    case "mine", "award" -> {
                        g.drawOval(5,2,14,14);
                        line(g,7,15, 6,22, 12,19, 18,22, 17,15);
                        line(g,9,9, 11,11, 15,7);
                    }
                    case "schedule" -> {
                        g.drawRoundRect(3,5,18,16,4,4);
                        g.drawLine(3,10,21,10); g.drawLine(8,3,8,7); g.drawLine(16,3,16,7);
                        g.fillOval(7,14,3,3); g.fillOval(13,14,3,3);
                    }
                    case "clock" -> { g.drawOval(3,3,18,18); line(g,12,7,12,12,16,14); }
                    case "users", "roster" -> {
                        g.drawOval(5,3,8,8); g.drawArc(2,14,14,12,0,180);
                        g.drawArc(12,3,8,8,-70,140); g.drawArc(10,14,12,12,0,75);
                    }
                    case "user" -> { g.drawOval(8,3,8,8); g.drawArc(4,14,16,14,0,180); }
                    case "exit" -> { line(g,13,3,20,3,20,21,13,21); line(g,8,7,3,12,8,17); g.drawLine(3,12,15,12); }
                    case "search" -> { g.drawOval(3,3,14,14); g.drawLine(15,15,21,21); }
                    case "refresh" -> { g.drawArc(4,4,16,16,-20,300); line(g,17,3,20,10,13,10); }
                    case "plus" -> { g.drawLine(5,12,19,12); g.drawLine(12,5,12,19); }
                    case "back" -> { g.drawLine(3,12,20,12); line(g,14,6,20,12,14,18); }
                    case "code" -> { line(g,7,6,1,12,7,18); line(g,17,6,23,12,17,18); g.drawLine(14,3,10,21); }
                    case "data" -> {
                        g.drawOval(4,3,16,6); g.drawLine(4,6,4,18); g.drawLine(20,6,20,18);
                        g.drawArc(4,9,16,6,180,180); g.drawArc(4,15,16,6,180,180);
                    }
                    case "screen" -> { g.drawRoundRect(2,3,20,14,3,3); line(g,12,17,12,21); g.drawLine(7,21,17,21); }
                    case "mail" -> { g.drawRoundRect(2,4,20,16,5,5); line(g,3,6,12,13,21,6); }
                    case "lock" -> { g.drawRoundRect(5,10,14,11,4,4); g.drawArc(8,2,8,14,0,180); g.drawLine(12,14,12,16); }
                    case "chart" -> { g.drawLine(4,20,4,13); g.drawLine(11,20,11,4); g.drawLine(18,20,18,9); }
                    case "down" -> line(g,5,9,12,16,19,9);
                    case "left" -> line(g,15,5,8,12,15,19);
                    case "logo" -> {
                        g.setStroke(new BasicStroke(1.45f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                        g.drawLine(4,2,20,2);
                        g.drawLine(4,22,20,22);
                        line(g,6,2,6,6,18,18,18,22);
                        line(g,18,2,18,6,6,18,6,22);
                        g.fill(path(9,5,15,5,12,8));
                        g.fill(path(8,20,12,16,16,20));
                        g.fill(path(2,12,4,10,6,12,4,14));
                        g.fill(path(18,12,20,10,22,12,20,14));
                    }
                    default -> throw new IllegalArgumentException(name);
                }
                g.dispose();
            }
        };
    }

    private static Path2D path(int... xy) {
        Path2D p = new Path2D.Double();
        p.moveTo(xy[0],xy[1]);
        for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i],xy[i+1]);
        return p;
    }

    private static void line(Graphics2D g, int... xy) { g.draw(path(xy)); }

    private static void diamond(Graphics2D g,int x,int y,int radius) {
        g.fill(path(x-radius,y,x,y-radius,x+radius,y,x,y+radius));
    }

    private static Paint brass(int x,int width) {
        return new LinearGradientPaint(x,0,x+width,0,new float[]{0,.24f,.52f,.84f,1},
                new Color[]{new Color(0xBF8D39),new Color(0xF6D995),new Color(0xDDAD51),
                        new Color(0xF6DFAC),new Color(0xC39645)});
    }

    private static void glassHalf(Graphics2D graphics,int direction) {
        var g = (Graphics2D)graphics.create();
        g.scale(1,direction);
        var glass = new Path2D.Double();
        glass.moveTo(-65,-112);
        glass.curveTo(-71,-36,-6,-28,-5,0);
        glass.lineTo(5,0);
        glass.curveTo(6,-28,71,-36,65,-112);
        g.setPaint(new GradientPaint(-65,0,Color.WHITE,55,0,new Color(0xFFF8E7)));
        g.fill(glass);
        g.setColor(new Color(0xD8BE88));
        g.setStroke(new BasicStroke(1.4f));
        g.draw(glass);
        g.clip(glass);
        var sand = new Path2D.Double();
        sand.moveTo(-68,-114);
        if(direction == 1) {
            sand.lineTo(-68,-66);
            sand.curveTo(-29,-75,8,-44,70,-69);
            sand.lineTo(68,0);
            sand.lineTo(-68,0);
        } else {
            sand.lineTo(-68,-98);
            sand.curveTo(-40,-96,-13,-65,0,-66);
            sand.curveTo(19,-67,43,-98,68,-96);
            sand.lineTo(68,-114);
        }
        g.setPaint(new GradientPaint(-50,-90,new Color(0xF0C870),50,-20,GOLD));
        g.fill(sand);
        g.setColor(new Color(255,255,255,185));
        g.setStroke(new BasicStroke(5,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.draw(new CubicCurve2D.Double(-55,-98,-54,-70,-44,-59,-37,-52));
        g.dispose();
    }

    private static void hourglass(Graphics2D g) {
        g.setColor(new Color(0xEAD9B5));
        g.fillOval(-125,126,250,21);
        for(int dir : new int[]{-1,1}) {
            int x = dir*82-5;
            g.setPaint(brass(x,10));
            g.fillRect(x,-117,10,234);
            g.setColor(GOLD);
            for(int y : new int[]{-108,-102,98,104}) g.fillRoundRect(x-3,y,16,4,3,3);
            glassHalf(g,dir);
        }
        g.setColor(GOLD);
        g.fillRoundRect(-1,-3,2,71,2,2);
        for(int i=0;i<10;i++) g.fillOval((i%3-1)*4,8+i*6,2,2);
        for (int dir : new int[]{-1,1}) {
            g.setPaint(brass(-104,208));
            g.fillRoundRect(-104,dir*119-7,208,14,8,8);
            g.fillRoundRect(-94,dir*129-4,188,8,5,5);
            g.setColor(new Color(0xBB8B39));
            g.drawLine(-96,dir*125,96,dir*125);
        }
    }

    static JPanel story() {
        var p = new JPanel(new BorderLayout()) {
            protected void paintComponent(Graphics graphics) {
                var g = smooth(graphics);
                int w=getWidth(), h=getHeight();
                g.setPaint(new GradientPaint(0,0,BEIGE,w,h,new Color(0xF2E4C7)));
                g.fillRoundRect(0,0,w,h,46,46);
                g.translate(w/2,h*.455);
                double scale = Math.min(w/510d,h/688d);
                g.scale(scale,scale);
                g.setColor(new Color(0xFCF7EC));
                g.fillOval(-159,-159,318,318);
                g.setColor(new Color(0xD9BD80));
                g.setStroke(new BasicStroke(1));
                g.drawOval(-166,-166,332,332);
                g.drawOval(-184,-184,368,368);
                for(int i=0;i<60;i++) {
                    if(i%15==0) diamond(g,0,-175,6);
                    else g.drawLine(0,-181,0,i%5==0 ? -170 : -177);
                    g.rotate(Math.PI/30);
                }
                for(int dir : new int[]{-1,1}) {
                    g.drawLine(189*dir,0,217*dir,0);
                    diamond(g,223*dir,0,4);
                }
                hourglass(g);
                g.dispose();
            }
        };
        p.setOpaque(false);
        return p;
    }

    static JPanel cover(long id) {
        int index = Math.floorMod(id-1,4);
        Color[] palette = {CHAMPAGNE,BEIGE,SAND,CREAM};
        String[] icons = {"code","screen","data","courses"};
        var p = new JPanel(new BorderLayout()) {
            protected void paintComponent(Graphics graphics) {
                var g = smooth(graphics);
                int w=getWidth(), h=getHeight();
                g.setClip(new RoundRectangle2D.Double(0,0,w,h,20,20));
                g.setPaint(new GradientPaint(0,h,palette[index],w,0,CREAM));
                g.fillRect(0,0,w,h);
                g.setStroke(new BasicStroke(1));
                g.setColor(new Color(191,147,66,96));
                for (int r=30; r<=80; r+=10) g.drawOval(-r,h-r,2*r,2*r);
                for (int r=30; r<=60; r+=10) g.drawOval(w-r,h+15-r,2*r,2*r);
                g.setColor(GOLD);
                diamond(g,42,h-42,4);
                diamond(g,w-26,h-16,3);
                g.dispose();
            }
        };
        p.setOpaque(false);
        p.add(new JLabel(icon(icons[index],36,BRONZE)));
        p.setPreferredSize(new Dimension(0,79));
        return p;
    }
}
