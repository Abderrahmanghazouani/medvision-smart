package ma.medvision.exam.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

/** Événement publié par segmentation-service (catalogue des événements). On ne garde que ce qui nous sert. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SegmentationTermineeEvent(
        UUID eventId,
        String type,
        Instant occurredAt,
        String correlationId,
        UUID segmentationId,
        UUID examId,
        String modele
) {
}
