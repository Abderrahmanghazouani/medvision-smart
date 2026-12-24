package ma.medvision.review.service;

import ma.medvision.review.exception.DecisionInvalideException;
import ma.medvision.review.exception.FichierTropGrosException;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Un masque corrigé doit être un vrai PNG (les masques sont en PNG partout dans le projet). */
@Component
public class ValidateurMasque {

    static final long TAILLE_MAX = 10L * 1024 * 1024;

    public record MasqueVerifie(int largeur, int hauteur) {
    }

    public MasqueVerifie verifier(byte[] contenu) {
        if (contenu.length > TAILLE_MAX) {
            throw new FichierTropGrosException("Le masque dépasse 10 Mo");
        }
        boolean png = contenu.length > 4 && (contenu[0] & 0xFF) == 0x89 && contenu[1] == 'P' && contenu[2] == 'N' && contenu[3] == 'G';
        if (!png) {
            throw new DecisionInvalideException("Le masque corrigé doit être une image PNG");
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(contenu));
            if (image == null) {
                throw new DecisionInvalideException("Le masque corrigé n'est pas une image lisible");
            }
            return new MasqueVerifie(image.getWidth(), image.getHeight());
        } catch (IOException e) {
            throw new DecisionInvalideException("Le masque corrigé n'est pas une image lisible");
        }
    }
}
