package ma.medvision.exam.messaging;

import ma.medvision.exam.config.RabbitConfig;
import ma.medvision.exam.service.StatutExamenService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Paquetage messaging : les deux consommateurs d'exam-image-service.
 * Si la méthode lève une exception, Spring réessaie (3 fois), puis envoie le message dans la DLQ.
 */
@Component
public class EvenementsListener {

    private final StatutExamenService statuts;

    public EvenementsListener(StatutExamenService statuts) {
        this.statuts = statuts;
    }

    @RabbitListener(queues = RabbitConfig.FILE_SEGMENTATION_TERMINEE)
    public void surSegmentationTerminee(SegmentationTermineeEvent evt) {
        statuts.segmentationTerminee(evt.eventId(), RabbitConfig.CLE_SEGMENTATION_TERMINEE, evt.examId());
    }

    @RabbitListener(queues = RabbitConfig.FILE_MASQUE_VALIDE)
    public void surMasqueValide(MasqueValideEvent evt) {
        statuts.masqueValide(evt.eventId(), RabbitConfig.CLE_MASQUE_VALIDE, evt.examId());
    }
}
