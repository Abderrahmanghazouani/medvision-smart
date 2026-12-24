package ma.medvision.review.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

/** Publié par segmentation-service quand une tâche passe à TERMINEE. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SegmentationTermineeEvent(
        UUID eventId,
        String type,
        Instant occurredAt,
        String correlationId,
        UUID segmentationId,
        UUID examId,
        String modele,
        String jeuDonnees,
        String maskUrl
) {
}
