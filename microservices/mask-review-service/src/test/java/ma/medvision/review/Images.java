package ma.medvision.review;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class Images {

    private Images() {
    }

    /** Un masque binaire en PNG (noir, avec un carré blanc). */
    static byte[] masquePng(int largeur, int hauteur) {
        BufferedImage image = new BufferedImage(largeur, hauteur, BufferedImage.TYPE_BYTE_GRAY);
        for (int x = largeur / 4; x < largeur / 2; x++) {
            for (int y = hauteur / 4; y < hauteur / 2; y++) {
                image.getRaster().setSample(x, y, 0, 255);
            }
        }
        try {
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            ImageIO.write(image, "png", sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
