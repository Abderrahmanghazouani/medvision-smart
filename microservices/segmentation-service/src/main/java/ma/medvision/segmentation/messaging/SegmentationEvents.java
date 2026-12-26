package ma.medvision.segmentation.messaging;

import java.util.Map;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class SegmentationEvents {
    public static final String EXCHANGE="medvision.events";
    private final RabbitTemplate rabbit;
    public SegmentationEvents(RabbitTemplate rabbit){this.rabbit=rabbit;}
    public void completed(Map<String,Object> event){rabbit.convertAndSend(EXCHANGE,"segmentation.terminee",event);}
}
