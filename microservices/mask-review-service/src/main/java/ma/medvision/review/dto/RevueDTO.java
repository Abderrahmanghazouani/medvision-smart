package ma.medvision.review.dto;

import ma.medvision.review.entity.StatutRevue;

import java.time.Instant;
import java.util.UUID;

/**
 * Une revue avec sa dernière décision.
 * verrou : à renvoyer avec la décision ; s'il a changé entre-temps, l'API répond 409.
 */
public record RevueDTO(
        UUID revueId,
        UUID segmentationId,
        UUID examId,
        String modele,
        String masqueSourceUrl,
        StatutRevue statut,
        Instant dateCreation,
        Instant dateDerniereDecision,
        int verrou,
        DecisionDTO derniereDecision
) {
}
