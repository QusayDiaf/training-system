package client.view;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;

public final class KairosIcon {
    public static void main(String[] args) throws Exception {
        for (int size : new int[]{16,32,64,128,256,512,1024}) {
            var image = new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            g.scale(size/1024d,size/1024d);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(120,90,new Color(0xFFFDFA),825,925,new Color(0xEED6A5)));
            g.fillRoundRect(50,50,924,924,226,226);
            g.setColor(new Color(0xC89941));
            g.setStroke(new BasicStroke(12));
            g.drawRoundRect(80,80,864,864,192,192);
            g.setColor(new Color(0xFFF9EB));
            g.fillOval(161,161,702,702);
            g.setStroke(new BasicStroke(5));
            g.setColor(new Color(0xDFC087));
            g.drawOval(165,165,694,694);
            Artwork.icon("logo",574,new Color(0xAD7015)).paintIcon(null,g,225,225);
            g.dispose();
            ImageIO.write(image,"PNG",new File(args[0],size+".png"));
        }
    }
}
