package ma.medvision.review.messaging;

import ma.medvision.review.config.RabbitConfig;
import ma.medvision.review.service.RevueService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** segmentation.terminee -> une revue EN_ATTENTE. En cas d'erreur : 3 nouvelles tentatives puis DLQ. */
@Component
public class SegmentationTermineeListener {

    private final RevueService revues;

    public SegmentationTermineeListener(RevueService revues) {
        this.revues = revues;
    }

    @RabbitListener(queues = RabbitConfig.FILE_SEGMENTATION_TERMINEE)
    public void surSegmentationTerminee(SegmentationTermineeEvent evt) {
        revues.creerDepuisEvenement(evt);
    }
}
