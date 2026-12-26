package ma.medvision.segmentation.messaging;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;

class RabbitJsonConverterTest {
    @Test void publishesContractPayloadAsJson() throws Exception {
        var mapper=new ObjectMapper(); var converter=new Jackson2JsonMessageConverter(mapper);
        var id=UUID.randomUUID(); var event=Map.of("type","segmentation.terminee","segmentationId",id,"latenceMs",12.5);
        var properties=new MessageProperties(); var message=converter.toMessage(event,properties);
        assertEquals(MessageProperties.CONTENT_TYPE_JSON,properties.getContentType());
        var payload=mapper.readTree(message.getBody());
        assertEquals("segmentation.terminee",payload.get("type").asText());
        assertEquals(id.toString(),payload.get("segmentationId").asText());
    }
}
