package ma.medvision.exam.service;

import ma.medvision.exam.config.TeleversementProperties;
import ma.medvision.exam.exception.FichierTropGrosException;
import ma.medvision.exam.exception.FormatNonPrisEnChargeException;
import ma.medvision.exam.exception.MetadonneeIdentifianteException;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.Map;
import java.util.Set;

/**
 * Toutes les vérifications de UC-01, AVANT tout enregistrement
 * (une image refusée ne laisse aucune trace, ni dans MinIO ni en base).
 */
@Component
public class ValidateurTeleversement {

    /**
     * Clés refusées (diagramme de classes : nom, prénom, date de naissance, numéro de dossier).
     * On compare des clés « normalisées » : minuscules, sans accents, sans espaces ni tirets.
     * Ainsi "Prénom", "prenom", "date_de_naissance" ou "Numéro-Dossier" sont tous reconnus.
     */
    private static final Set<String> CLES_IDENTIFIANTES = Set.of(
            "nom", "prenom", "nomprenom", "nomcomplet",
            "datenaissance", "datedenaissance",
            "numerodossier", "numerodedossier", "ndossier", "nodossier");

    private final long tailleMax;

    public ValidateurTeleversement(TeleversementProperties props) {
        this.tailleMax = props.tailleMaxOctets();
    }

    /** Ce qu'on a appris de l'image pendant la vérification. */
    public record ImageVerifiee(String typeMime, String extension, int largeur, int hauteur) {
    }

    /** Étape 2 de UC-01 : format et taille. */
    public ImageVerifiee verifierImage(byte[] contenu) {
        if (contenu == null || contenu.length == 0) {
            throw new FormatNonPrisEnChargeException("Aucune image reçue");
        }
        if (contenu.length > tailleMax) {
            throw new FichierTropGrosException("Le fichier fait " + contenu.length + " octets, la limite est de 10 Mo");
        }
        // On regarde les premiers octets (« nombre magique »), pas l'extension ni le Content-Type,
        // car ceux-là sont choisis par le client et peuvent mentir.
        String typeMime;
        String extension;
        if (commencePar(contenu, 0x89, 0x50, 0x4E, 0x47)) {          // \x89PNG
            typeMime = "image/png";
            extension = "png";
        } else if (commencePar(contenu, 0xFF, 0xD8, 0xFF)) {         // JPEG
            typeMime = "image/jpeg";
            extension = "jpg";
        } else {
            throw new FormatNonPrisEnChargeException("Seuls les formats PNG et JPEG sont acceptés");
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(contenu));
            if (image == null) {
                throw new FormatNonPrisEnChargeException("Le fichier n'est pas une image lisible");
            }
            return new ImageVerifiee(typeMime, extension, image.getWidth(), image.getHeight());
        } catch (IOException e) {
            throw new FormatNonPrisEnChargeException("Le fichier n'est pas une image lisible");
        }
    }

    /** Étape 3 de UC-01 : aucune métadonnée identifiante. */
    public void verifierMetadonnees(Map<String, String> metadonnees) {
        if (metadonnees == null) {
            return;
        }
        for (String cle : metadonnees.keySet()) {
            if (CLES_IDENTIFIANTES.contains(normaliser(cle))) {
                throw new MetadonneeIdentifianteException(cle);
            }
        }
    }

    static String normaliser(String cle) {
        String sansAccents = Normalizer.normalize(cle, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sansAccents.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private static boolean commencePar(byte[] contenu, int... octets) {
        if (contenu.length < octets.length) {
            return false;
        }
        for (int i = 0; i < octets.length; i++) {
            if ((contenu[i] & 0xFF) != octets[i]) {
                return false;
            }
        }
        return true;
    }
}
