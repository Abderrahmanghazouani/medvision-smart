package ma.medvision.exam;

import ma.medvision.exam.config.RabbitConfig;
import ma.medvision.exam.dto.ExamenCreationDTO;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.Modalite;
import ma.medvision.exam.entity.StatutExamen;
import ma.medvision.exam.repository.EvenementTraiteRepository;
import ma.medvision.exam.repository.ExamenRepository;
import ma.medvision.exam.service.ExamenService;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * On joue le rôle d'Anas (segmentation-service) et de mask-review-service :
 * on publie de vrais messages JSON dans un vrai RabbitMQ, puis on regarde le statut de l'examen.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class EvenementsListenerTest {

    @Autowired ExamenService examens;
    @Autowired ExamenRepository repository;
    @Autowired EvenementTraiteRepository traites;
    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;

    private Examen nouvelExamen() {
        return nouvelExamen(JeuDonnees.BUSI, Modalite.ECHOGRAPHIE);
    }

    private Examen nouvelExamen(JeuDonnees jeu, Modalite modalite) {
        return examens.creer(new ExamenCreationDTO(jeu, modalite, null, null, Map.of()),
                Images.png(8, 8), "x.png", UUID.randomUUID());
    }

    /** Publie un JSON brut, comme le ferait un autre service (sans en-tête de type Java). */
    private void publier(String routingKey, String json) {
        Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json")
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        rabbit.send(RabbitConfig.EXCHANGE_EVENEMENTS, routingKey, message);
    }

    private String segmentationTerminee(UUID eventId, UUID examId) {
        return segmentationTerminee(eventId, examId, "BUSI");
    }

    private String segmentationTerminee(UUID eventId, UUID examId, String jeu) {
        return """
                {"eventId":"%s","type":"segmentation.terminee","occurredAt":"2026-12-24T10:15:30Z",
                 "correlationId":"c1","segmentationId":"%s","examId":"%s","modele":"SEGFORMER","jeuDonnees":"%s",
                 "maskUrl":"http://minio/masks/x.png","largeur":8,"hauteur":8,"latenceMs":41.7,"surfacePx":12}
                """.formatted(eventId, UUID.randomUUID(), examId, jeu);
    }

    private StatutExamen statut(Examen examen) {
        return repository.findById(examen.getId()).orElseThrow().getStatut();
    }

    @Test
    void segmentationTermineePuisMasqueValideFontAvancerLExamen() {
        Examen examen = nouvelExamen();

        publier("segmentation.terminee", segmentationTerminee(UUID.randomUUID(), examen.getId()));
        await().atMost(Duration.ofSeconds(10)).until(() -> statut(examen) == StatutExamen.SEGMENTE);

        publier("masque.valide", """
                {"eventId":"%s","type":"masque.valide","occurredAt":"2026-12-24T10:42:05Z","correlationId":"c2",
                 "revueId":"%s","segmentationId":"%s","examId":"%s","decision":"CORRIGER","version":1,
                 "auteurId":"%s","masqueValideUrl":"http://minio/reviewed-masks/x.png"}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), examen.getId(), UUID.randomUUID()));
        await().atMost(Duration.ofSeconds(10)).until(() -> statut(examen) == StatutExamen.VALIDE);
    }

    @Test
    void unExamenKvasirAvanceQueSegmentationEcriveKvasirOuKvasirSeg() {
        Examen a = nouvelExamen(JeuDonnees.KVASIR, Modalite.COLOSCOPIE);
        Examen b = nouvelExamen(JeuDonnees.KVASIR, Modalite.COLOSCOPIE);
        publier("segmentation.terminee", segmentationTerminee(UUID.randomUUID(), a.getId(), "KVASIR_SEG"));
        publier("segmentation.terminee", segmentationTerminee(UUID.randomUUID(), b.getId(), "KVASIR"));
        await().atMost(Duration.ofSeconds(10)).until(() -> statut(a) == StatutExamen.SEGMENTE && statut(b) == StatutExamen.SEGMENTE);
    }

    @Test
    void unEvenementRecuDeuxFoisNEstTraiteQuUneFois() {
        Examen examen = nouvelExamen();
        UUID eventId = UUID.randomUUID();
        String json = segmentationTerminee(eventId, examen.getId());

        publier("segmentation.terminee", json);
        publier("segmentation.terminee", json);      // doublon : RabbitMQ peut livrer deux fois

        await().atMost(Duration.ofSeconds(10)).until(() -> traites.existsById(eventId));
        await().pollDelay(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).until(() ->
                admin.getQueueInfo(RabbitConfig.FILE_SEGMENTATION_TERMINEE).getMessageCount() == 0);
        assertThat(statut(examen)).isEqualTo(StatutExamen.SEGMENTE);
        assertThat(traites.findAll()).filteredOn(t -> t.getEventId().equals(eventId)).hasSize(1);
    }

    @Test
    void unMessageIllisibleFinitDansLaDlq() {
        String dlq = RabbitConfig.FILE_SEGMENTATION_TERMINEE + ".dlq";
        admin.purgeQueue(dlq, false);

        publier("segmentation.terminee", "{\"eventId\": \"pas-un-uuid\"}");

        // 4 essais (100 ms, 200 ms, 400 ms) puis rejet sans remise en file -> DLQ
        await().atMost(Duration.ofSeconds(15)).until(() -> {
            Properties info = admin.getQueueProperties(dlq);
            return info != null && ((Integer) info.get(org.springframework.amqp.rabbit.core.RabbitAdmin.QUEUE_MESSAGE_COUNT)) == 1;
        });
    }
}
