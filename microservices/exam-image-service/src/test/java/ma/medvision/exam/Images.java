package ma.medvision.exam;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

/** Fabrique de petites images pour les tests. */
final class Images {

    private Images() {
    }

    static byte[] png(int largeur, int hauteur) {
        return encoder(new BufferedImage(largeur, hauteur, BufferedImage.TYPE_INT_RGB), "png");
    }

    static byte[] jpeg(int largeur, int hauteur) {
        return encoder(new BufferedImage(largeur, hauteur, BufferedImage.TYPE_INT_RGB), "jpg");
    }

    /** Du « bruit » aléatoire se compresse mal : l'image devient lourde (pour le test du 413). */
    static byte[] pngLourd(int cote) {
        BufferedImage image = new BufferedImage(cote, cote, BufferedImage.TYPE_INT_RGB);
        Random hasard = new Random(42);
        for (int x = 0; x < cote; x++) {
            for (int y = 0; y < cote; y++) {
                image.setRGB(x, y, hasard.nextInt());
            }
        }
        return encoder(image, "png");
    }

    private static byte[] encoder(BufferedImage image, String format) {
        try {
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            ImageIO.write(image, format, sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
