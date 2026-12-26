package ma.medvision.review.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ côté mask-review-service :
 * - consomme segmentation.terminee sur review.segmentation-terminee.q (+ DLQ) ;
 * - publie masque.valide sur l'exchange medvision.events (les files des consommateurs sont
 *   déclarées par segmentation-service et exam-image-service).
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE_EVENEMENTS = "medvision.events";
    public static final String EXCHANGE_DLX = "medvision.dlx";

    public static final String FILE_SEGMENTATION_TERMINEE = "review.segmentation-terminee.q";
    public static final String CLE_SEGMENTATION_TERMINEE = "segmentation.terminee";
    public static final String CLE_MASQUE_VALIDE = "masque.valide";

    @Bean
    TopicExchange exchangeEvenements() {
        return ExchangeBuilder.topicExchange(EXCHANGE_EVENEMENTS).durable(true).build();
    }

    @Bean
    DirectExchange exchangeDlx() {
        return ExchangeBuilder.directExchange(EXCHANGE_DLX).durable(true).build();
    }

    @Bean
    Declarables fileSegmentationTerminee(TopicExchange exchangeEvenements, DirectExchange exchangeDlx) {
        String dlq = FILE_SEGMENTATION_TERMINEE + ".dlq";
        Queue file = QueueBuilder.durable(FILE_SEGMENTATION_TERMINEE)
                .withArgument("x-dead-letter-exchange", EXCHANGE_DLX)
                .withArgument("x-dead-letter-routing-key", dlq)
                .build();
        Queue fileDlq = QueueBuilder.durable(dlq).build();
        return new Declarables(file, fileDlq,
                BindingBuilder.bind(file).to(exchangeEvenements).with(CLE_SEGMENTATION_TERMINEE),
                BindingBuilder.bind(fileDlq).to(exchangeDlx).with(dlq));
    }

    /** JSON dans les deux sens ; à la lecture, on suit le type du paramètre de la méthode @RabbitListener. */
    @Bean
    MessageConverter convertisseurJson(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter convertisseur = new Jackson2JsonMessageConverter(objectMapper);
        convertisseur.setAlwaysConvertToInferredType(true);
        return convertisseur;
    }
}
