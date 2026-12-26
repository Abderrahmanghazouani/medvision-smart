package ma.medvision.segmentation.config;

import ma.medvision.segmentation.messaging.SegmentationEvents;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;

@Configuration
public class MessagingConfig {
    @Bean Jackson2JsonMessageConverter rabbitJsonMessageConverter(ObjectMapper mapper){return new Jackson2JsonMessageConverter(mapper);}
    @Bean TopicExchange medvisionEvents(){return new TopicExchange(SegmentationEvents.EXCHANGE,true,false);}
    @Bean DirectExchange medvisionDeadLetterExchange(){return new DirectExchange("medvision.dlx",true,false);}
    @Bean Queue reviewedMaskDeadLetterQueue(){return QueueBuilder.durable("segmentation.masque-valide.dlq").build();}
    @Bean Binding reviewedMaskDeadLetterBinding(Queue reviewedMaskDeadLetterQueue,DirectExchange medvisionDeadLetterExchange){return BindingBuilder.bind(reviewedMaskDeadLetterQueue).to(medvisionDeadLetterExchange).with("segmentation.masque-valide.dlq");}
}
