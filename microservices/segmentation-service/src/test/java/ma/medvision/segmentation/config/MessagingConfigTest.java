package ma.medvision.segmentation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessagingConfigTest {
    @Test void exchangesMatchExamAndReviewServices() {
        var config = new MessagingConfig();
        var events = config.medvisionEvents();
        var dlx = config.medvisionDeadLetterExchange();
        assertEquals("medvision.events", events.getName());
        assertEquals("topic", events.getType());
        assertEquals("medvision.dlx", dlx.getName());
        assertEquals("direct", dlx.getType());
    }
}
