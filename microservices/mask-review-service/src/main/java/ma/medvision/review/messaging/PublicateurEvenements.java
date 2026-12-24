package ma.medvision.review.messaging;

import ma.medvision.review.config.RabbitConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publie masque.valide : message persistant, puis on attend la confirmation de RabbitMQ
 * (publisher confirms) avant de considérer l'envoi réussi.
 */
@Component
public class PublicateurEvenements {

    private static final Logger log = LoggerFactory.getLogger(PublicateurEvenements.class);

    private final RabbitTemplate rabbit;

    public PublicateurEvenements(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    public void publierMasqueValide(MasqueValideEvent evt) {
        rabbit.invoke(operations -> {
            operations.convertAndSend(RabbitConfig.EXCHANGE_EVENEMENTS, RabbitConfig.CLE_MASQUE_VALIDE, evt, message -> {
                message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                message.getMessageProperties().setMessageId(evt.eventId().toString());
                return message;
            });
            operations.waitForConfirmsOrDie(5_000);   // lève une exception si RabbitMQ ne confirme pas
            return null;
        });
        log.info("masque.valide publié pour la revue {} (version {})", evt.revueId(), evt.version());
    }
}
