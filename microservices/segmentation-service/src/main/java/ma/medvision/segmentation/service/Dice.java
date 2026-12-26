package ma.medvision.segmentation.service;

import java.io.ByteArrayInputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public final class Dice {
    private Dice() {}
    public static double png(byte[] left,byte[] right) throws Exception {
        BufferedImage a=ImageIO.read(new ByteArrayInputStream(left)), b=ImageIO.read(new ByteArrayInputStream(right));
        if(a==null||b==null) throw new IllegalArgumentException("Masks must be readable images");
        if(a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight()) throw new IllegalArgumentException("Mask dimensions differ");
        long areaA=0,areaB=0,intersection=0;
        for(int y=0;y<a.getHeight();y++) for(int x=0;x<a.getWidth();x++) {
            boolean av=((a.getRGB(x,y)>>>16)&255)>127, bv=((b.getRGB(x,y)>>>16)&255)>127;
            if(av)areaA++; if(bv)areaB++; if(av&&bv)intersection++;
        }
        long denominator=areaA+areaB;
        return denominator==0 ? 1.0 : 2.0*intersection/denominator;
    }
}
