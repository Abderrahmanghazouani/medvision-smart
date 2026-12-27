package ma.medvision.exam.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

/**
 * Jeu de données d'origine de l'image (diagramme de classes : BUSI, KVASIR).
 * Le contrat gRPC et segmentation-service écrivent aussi « KVASIR_SEG » : on accepte les deux
 * écritures en entrée (JSON et paramètres d'URL), et on garde KVASIR en base et en sortie.
 */
public enum JeuDonnees {
    BUSI,
    KVASIR;

    @JsonCreator
    public static JeuDonnees depuis(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        String v = valeur.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        if (v.equals("KVASIR_SEG")) {
            return KVASIR;
        }
        return JeuDonnees.valueOf(v);   // valeur inconnue : IllegalArgumentException -> 400
    }
}
