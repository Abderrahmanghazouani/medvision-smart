package ma.medvision.review.messaging;

import java.time.Instant;
import java.util.UUID;

/** Publié par NOUS après VALIDER ou CORRIGER (catalogue des événements, mêmes noms de champs). */
public record MasqueValideEvent(
        UUID eventId,
        String type,
        Instant occurredAt,
        String correlationId,
        UUID revueId,
        UUID segmentationId,
        UUID examId,
        String decision,
        int version,
        UUID auteurId,
        String masqueValideUrl
) {
}
