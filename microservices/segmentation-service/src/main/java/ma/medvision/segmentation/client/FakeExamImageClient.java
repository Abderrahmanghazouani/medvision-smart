package ma.medvision.segmentation.client;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component @Profile("fake-exam-image")
public class FakeExamImageClient implements ExamImageClient {
    @Override public ImageData fetch(String id) {
        try {
            var image=new java.awt.image.BufferedImage(64,48,java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics=image.createGraphics(); graphics.setColor(java.awt.Color.BLACK); graphics.fillRect(0,0,64,48);
            graphics.setColor(java.awt.Color.WHITE); graphics.fillOval(18,12,28,24); graphics.dispose();
            var bytes=new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(image,"png",bytes);
            return new ImageData("busi","image/png",bytes.toByteArray());
        } catch(java.io.IOException e) { throw new IllegalStateException("Could not create fake fixture",e); }
    }
}
