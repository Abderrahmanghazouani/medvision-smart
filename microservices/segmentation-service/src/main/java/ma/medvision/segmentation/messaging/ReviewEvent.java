package ma.medvision.segmentation.messaging;

import java.util.UUID;
public record ReviewEvent(UUID eventId, UUID revueId, UUID segmentationId, UUID examId, String decision, String masqueValideUrl) {}
