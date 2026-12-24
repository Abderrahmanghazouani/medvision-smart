package ma.medvision.review.dto;

import ma.medvision.review.entity.StatutRevue;
import ma.medvision.review.entity.TypeDecision;

import java.time.Instant;
import java.util.UUID;

/** {decisionId, version, statut} du dossier de conception, plus les détails utiles à l'historique. */
public record DecisionDTO(
        UUID decisionId,
        int version,
        StatutRevue statut,
        TypeDecision type,
        String commentaire,
        UUID auteurId,
        Instant date,
        boolean masqueCorrige
) {
}
