package ma.medvision.segmentation.service;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class DiceTest {
    private byte[] png(int[][] pixels) throws Exception {
        BufferedImage image=new BufferedImage(pixels[0].length,pixels.length,BufferedImage.TYPE_BYTE_GRAY);
        for(int y=0;y<pixels.length;y++) for(int x=0;x<pixels[y].length;x++) image.getRaster().setSample(x,y,0,pixels[y][x]);
        ByteArrayOutputStream out=new ByteArrayOutputStream(); ImageIO.write(image,"png",out); return out.toByteArray();
    }
    @Test void computesBinaryDice() throws Exception { assertEquals(.5,Dice.png(png(new int[][]{{255,255},{0,0}}),png(new int[][]{{255,0},{255,0}})),1e-9); }
    @Test void emptyMasksHaveDiceOne() throws Exception { assertEquals(1,Dice.png(png(new int[][]{{0,0}}),png(new int[][]{{0,0}}))); }
    @Test void rejectsDifferentDimensions() throws Exception { assertThrows(IllegalArgumentException.class,()->Dice.png(png(new int[][]{{0,0}}),png(new int[][]{{0}}))); }
    @Test void rejectsInvalidBytes() { assertThrows(IllegalArgumentException.class,()->Dice.png(new byte[]{1},new byte[]{2})); }
}
