package ma.medvision.exam.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

/** Événement publié par mask-review-service après une décision VALIDER ou CORRIGER. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MasqueValideEvent(
        UUID eventId,
        String type,
        Instant occurredAt,
        String correlationId,
        UUID revueId,
        UUID segmentationId,
        UUID examId,
        String decision,
        Integer version
) {
}
