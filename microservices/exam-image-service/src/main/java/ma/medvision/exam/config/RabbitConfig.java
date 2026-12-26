package ma.medvision.exam.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ du côté d'exam-image-service (chapitre « Contrats d'événements ») :
 * - exchange topic medvision.events (tous les événements métier) ;
 * - exchange direct medvision.dlx (les messages rejetés) ;
 * - nos deux files, chacune avec sa DLQ.
 * Déclarer un exchange qui existe déjà avec les mêmes réglages ne fait rien : chaque service peut
 * donc déclarer ce dont il a besoin sans gêner les autres.
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE_EVENEMENTS = "medvision.events";
    public static final String EXCHANGE_DLX = "medvision.dlx";

    public static final String FILE_SEGMENTATION_TERMINEE = "exam.segmentation-terminee.q";
    public static final String FILE_MASQUE_VALIDE = "exam.masque-valide.q";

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
        return fileAvecDlq(FILE_SEGMENTATION_TERMINEE, CLE_SEGMENTATION_TERMINEE, exchangeEvenements, exchangeDlx);
    }

    @Bean
    Declarables fileMasqueValide(TopicExchange exchangeEvenements, DirectExchange exchangeDlx) {
        return fileAvecDlq(FILE_MASQUE_VALIDE, CLE_MASQUE_VALIDE, exchangeEvenements, exchangeDlx);
    }

    /** Une file durable liée à sa routing key, et sa DLQ « <file>.dlq ». */
    private static Declarables fileAvecDlq(String nom, String cle, TopicExchange evenements, DirectExchange dlx) {
        Queue file = QueueBuilder.durable(nom)
                .withArgument("x-dead-letter-exchange", EXCHANGE_DLX)
                .withArgument("x-dead-letter-routing-key", nom + ".dlq")
                .build();
        Queue dlq = QueueBuilder.durable(nom + ".dlq").build();
        return new Declarables(file, dlq,
                BindingBuilder.bind(file).to(evenements).with(cle),
                BindingBuilder.bind(dlq).to(dlx).with(nom + ".dlq"));
    }

    /**
     * Les messages sont en JSON. On convertit vers le type du paramètre de la méthode @RabbitListener,
     * même si le producteur (Anas, Hiba) n'ajoute pas d'en-tête de type Java.
     */
    @Bean
    MessageConverter convertisseurJson(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter convertisseur = new Jackson2JsonMessageConverter(objectMapper);
        convertisseur.setAlwaysConvertToInferredType(true);
        return convertisseur;
    }
}
