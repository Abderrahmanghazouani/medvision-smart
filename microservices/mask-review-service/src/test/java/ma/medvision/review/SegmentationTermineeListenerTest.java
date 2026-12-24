package ma.medvision.review;

import ma.medvision.review.config.RabbitConfig;
import ma.medvision.review.entity.StatutRevue;
import ma.medvision.review.repository.EvenementTraiteRepository;
import ma.medvision.review.repository.RevueRepository;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** On joue le rôle d'Anas : segmentation-service publie segmentation.terminee. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class SegmentationTermineeListenerTest {

    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;
    @Autowired RevueRepository revues;
    @Autowired EvenementTraiteRepository traites;

    private void publier(String json) {
        rabbit.send(RabbitConfig.EXCHANGE_EVENEMENTS, RabbitConfig.CLE_SEGMENTATION_TERMINEE,
                MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8)).setContentType("application/json").build());
    }

    private static String evenement(UUID eventId, UUID segmentationId, UUID examId) {
        return """
                {"eventId":"%s","type":"segmentation.terminee","occurredAt":"2026-12-24T10:15:30Z","correlationId":"c1",
                 "segmentationId":"%s","examId":"%s","modele":"SEGFORMER","jeuDonnees":"BUSI",
                 "maskUrl":"http://minio/masks/%s.png?X-Amz-Signature=abc","largeur":562,"hauteur":471,
                 "latenceMs":41.7,"surfacePx":18342}
                """.formatted(eventId, segmentationId, examId, segmentationId);
    }

    @Test
    void creeUneRevueEnAttente() {
        UUID segmentation = UUID.randomUUID();
        UUID examen = UUID.randomUUID();

        publier(evenement(UUID.randomUUID(), segmentation, examen));

        await().atMost(Duration.ofSeconds(10)).until(() -> revues.existsBySegmentationId(segmentation));
        var revue = revues.findAll().stream().filter(r -> r.getSegmentationId().equals(segmentation)).findFirst().orElseThrow();
        assertThat(revue.getStatut()).isEqualTo(StatutRevue.EN_ATTENTE);
        assertThat(revue.getExamId()).isEqualTo(examen);
        assertThat(revue.getModele()).isEqualTo("SEGFORMER");
    }

    @Test
    void doublonsIgnoresMemeEventIdOuMemeSegmentation() {
        UUID segmentation = UUID.randomUUID();
        UUID examen = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        publier(evenement(eventId, segmentation, examen));
        publier(evenement(eventId, segmentation, examen));                 // même message livré deux fois
        publier(evenement(UUID.randomUUID(), segmentation, examen));       // même segmentation, autre eventId

        await().atMost(Duration.ofSeconds(10)).until(() -> traites.existsById(eventId));
        await().pollDelay(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).until(() ->
                admin.getQueueInfo(RabbitConfig.FILE_SEGMENTATION_TERMINEE).getMessageCount() == 0);
        assertThat(revues.findAll()).filteredOn(r -> r.getSegmentationId().equals(segmentation)).hasSize(1);
    }

    @Test
    void evenementIncompletFinitDansLaDlq() {
        String dlq = RabbitConfig.FILE_SEGMENTATION_TERMINEE + ".dlq";
        admin.purgeQueue(dlq, false);

        publier("{\"eventId\":\"" + UUID.randomUUID() + "\",\"type\":\"segmentation.terminee\"}");   // pas de segmentationId

        await().atMost(Duration.ofSeconds(15)).until(() -> {
            Properties info = admin.getQueueProperties(dlq);
            return info != null && ((Integer) info.get(RabbitAdmin.QUEUE_MESSAGE_COUNT)) == 1;
        });
    }
}
