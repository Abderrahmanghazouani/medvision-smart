package ma.medvision.exam.repository;

import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.StatutExamen;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Les filtres de GET /api/v1/exams. Chaque filtre est facultatif :
 * s'il vaut null, il ne s'applique pas (Specification.where(null) = « pas de condition »).
 */
public final class ExamenSpecifications {

    private ExamenSpecifications() {
    }

    public static Specification<Examen> filtres(JeuDonnees jeu, StatutExamen statut, LocalDate du, LocalDate au) {
        return Specification.where(jeu == null ? null : egal("jeuDonnees", jeu))
                .and(statut == null ? null : egal("statut", statut))
                .and(du == null ? null : (root, q, cb) ->
                        cb.greaterThanOrEqualTo(root.get("dateCreation"), du.atStartOfDay().toInstant(ZoneOffset.UTC)))
                .and(au == null ? null : (root, q, cb) ->        // "au" inclus : jusqu'à la fin de ce jour
                        cb.lessThan(root.get("dateCreation"), au.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
    }

    private static Specification<Examen> egal(String champ, Object valeur) {
        return (root, q, cb) -> cb.equal(root.get(champ), valeur);
    }
}
