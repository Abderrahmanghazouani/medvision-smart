package ma.medvision.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.medvision.review.config.RabbitConfig;
import ma.medvision.review.entity.Revue;
import ma.medvision.review.entity.TypeDecision;
import ma.medvision.review.repository.RevueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * API REST de la revue + publication de masque.valide dans un vrai RabbitMQ.
 * Pour écouter ce qu'on publie, le test crée sa propre file liée à masque.valide.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class RevueApiTest {

    private static final String RADIOLOGUE = UUID.randomUUID().toString();
    private static final String FILE_ESPION = "test.masque-valide.q";

    @Autowired MockMvc mvc;
    @Autowired RevueRepository repository;
    @Autowired FauxStockage stockage;
    @Autowired RabbitTemplate rabbit;
    @Autowired AmqpAdmin admin;
    @Autowired ObjectMapper json;
    @Autowired TransactionTemplate transaction;

    @BeforeEach
    void preparer() {
        repository.deleteAll();
        Queue espion = new Queue(FILE_ESPION, false, false, true);
        admin.declareQueue(espion);
        admin.declareBinding(BindingBuilder.bind(espion).to(new TopicExchange(RabbitConfig.EXCHANGE_EVENEMENTS))
                .with(RabbitConfig.CLE_MASQUE_VALIDE));
        admin.purgeQueue(FILE_ESPION, false);
    }

    private Revue revueEnAttente() {
        String urlSource = "http://minio-test/masks/" + UUID.randomUUID() + ".png";
        stockage.publierSource(urlSource, Images.masquePng(32, 32));
        return repository.save(new Revue(UUID.randomUUID(), UUID.randomUUID(), "SEGFORMER", urlSource));
    }

    private MockMultipartHttpServletRequestBuilder decision(Revue revue, TypeDecision type) {
        MockMultipartHttpServletRequestBuilder requete = multipart("/api/v1/reviews/{id}/decision", revue.getId());
        requete.param("type", type.name()).param("commentaire", "contour vérifié");
        requete.header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE");
        return requete;
    }

    private JsonNode evenementPublie() throws Exception {
        Message message = rabbit.receive(FILE_ESPION, 5_000);
        assertThat(message).as("un événement masque.valide doit être publié").isNotNull();
        return json.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
    }

    @Test
    void validerCreeLaVersion1EtPublieMasqueValide() throws Exception {
        Revue revue = revueEnAttente();

        mvc.perform(decision(revue, TypeDecision.VALIDER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.statut").value("VALIDEE"))
                .andExpect(jsonPath("$.decisionId").exists());

        JsonNode evt = evenementPublie();
        assertThat(evt.get("type").asText()).isEqualTo("masque.valide");
        assertThat(evt.get("decision").asText()).isEqualTo("VALIDER");
        assertThat(evt.get("revueId").asText()).isEqualTo(revue.getId().toString());
        assertThat(evt.get("examId").asText()).isEqualTo(revue.getExamId().toString());
        assertThat(evt.get("version").asInt()).isEqualTo(1);
        assertThat(evt.get("masqueValideUrl").asText()).isEqualTo(revue.getMasqueSourceUrl());   // masque de l'IA

        mvc.perform(get("/api/v1/reviews/{id}/masque-valide", revue.getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
    }

    @Test
    void corrigerAvecMasqueLeRangeDansReviewedMasks() throws Exception {
        Revue revue = revueEnAttente();
        byte[] masque = Images.masquePng(40, 30);

        mvc.perform(decision(revue, TypeDecision.CORRIGER)
                        .file(new MockMultipartFile("masqueCorrige", "corrige.png", "image/png", masque)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CORRIGEE"));

        String cle = revue.getId() + "-v1.png";
        assertThat(stockage.contient(cle)).isTrue();
        assertThat(evenementPublie().get("masqueValideUrl").asText()).contains("reviewed-masks/" + cle);

        byte[] relu = mvc.perform(get("/api/v1/reviews/{id}/masque-valide", revue.getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(relu).isEqualTo(masque);
    }

    @Test
    void corrigerSansMasqueDonne400() throws Exception {
        mvc.perform(decision(revueEnAttente(), TypeDecision.CORRIGER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Décision invalide"));
    }

    @Test
    void rejeterEstHistoriseSansEvenement() throws Exception {
        Revue revue = revueEnAttente();

        mvc.perform(decision(revue, TypeDecision.REJETER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("REJETEE"));

        assertThat(rabbit.receive(FILE_ESPION, 1_000)).isNull();
        mvc.perform(get("/api/v1/reviews/{id}/masque-valide", revue.getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE")).andExpect(status().isConflict());
    }

    @Test
    void historiqueGardeToutesLesVersions() throws Exception {
        Revue revue = revueEnAttente();
        mvc.perform(decision(revue, TypeDecision.REJETER)).andExpect(status().isCreated());
        mvc.perform(decision(revue, TypeDecision.VALIDER)).andExpect(jsonPath("$.version").value(2));

        mvc.perform(get("/api/v1/reviews/{id}/historique", revue.getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("REJETER"))
                .andExpect(jsonPath("$[1].type").value("VALIDER"));

        mvc.perform(get("/api/v1/reviews/{id}", revue.getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(jsonPath("$.statut").value("VALIDEE"))
                .andExpect(jsonPath("$.derniereDecision.version").value(2))
                .andExpect(jsonPath("$.verrou").value(2));
    }

    // ---------- @Version ----------

    @Test
    void verrouPerimeDonne409() throws Exception {
        Revue revue = revueEnAttente();
        // Le radiologue A ouvre la revue : verrou = 0. Le radiologue B décide avant lui.
        mvc.perform(decision(revue, TypeDecision.VALIDER).param("verrou", "0")).andExpect(status().isCreated());

        // A envoie sa décision avec le verrou qu'il avait lu (0) : refusé
        mvc.perform(decision(revue, TypeDecision.REJETER).param("verrou", "0"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/reviews/{id}/historique", revue.getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void hibernateRefuseLaMiseAJourDUneRevuePerimee() throws Exception {
        Revue revue = revueEnAttente();
        Revue copieDeA = transaction.execute(t -> {                          // A lit la revue (verrou 0)
            Revue r = repository.findById(revue.getId()).orElseThrow();
            r.getDecisions().size();
            return r;
        });

        mvc.perform(decision(revue, TypeDecision.VALIDER)).andExpect(status().isCreated());   // B : verrou -> 1

        copieDeA.ajouterDecision(TypeDecision.REJETER, "trop tard", UUID.randomUUID());
        // UPDATE revue ... WHERE verrou = 0 : 0 ligne touchée -> exception (l'API la traduit en 409)
        assertThatThrownBy(() -> repository.saveAndFlush(copieDeA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    // ---------- lectures et erreurs ----------

    @Test
    void listeFiltreeParStatutEtExamen() throws Exception {
        Revue a = revueEnAttente();
        revueEnAttente();
        mvc.perform(decision(a, TypeDecision.REJETER)).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/reviews").header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE").param("statut", "EN_ATTENTE"))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/reviews").header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE").param("examId", a.getExamId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].statut").value("REJETEE"));
    }

    @Test
    void masqueValideEnAttenteDonne409() throws Exception {
        mvc.perform(get("/api/v1/reviews/{id}/masque-valide", revueEnAttente().getId()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE")).andExpect(status().isConflict());
    }

    @Test
    void revueInconnueDonne404() throws Exception {
        mvc.perform(get("/api/v1/reviews/{id}", UUID.randomUUID()).header("X-User-Id", RADIOLOGUE).header("X-User-Roles", "RADIOLOGUE")).andExpect(status().isNotFound());
    }

    @Test
    void sansUtilisateurDonne401() throws Exception {
        Revue revue = revueEnAttente();
        mvc.perform(multipart("/api/v1/reviews/{id}/decision", revue.getId()).param("type", "VALIDER"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unAdminPeutConsulterMaisPasDecider() throws Exception {
        Revue revue = revueEnAttente();
        String admin = UUID.randomUUID().toString();

        mvc.perform(get("/api/v1/reviews/{id}", revue.getId()).header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/reviews/{id}/historique", revue.getId()).header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/v1/reviews/{id}/decision", revue.getId()).param("type", "VALIDER")
                        .header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Rôle insuffisant"));
        // rien n'a changé : la revue attend toujours le radiologue
        mvc.perform(get("/api/v1/reviews/{id}/historique", revue.getId()).header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void sansRoleDonne403EtSansIdentiteDonne401SurLesLectures() throws Exception {
        mvc.perform(get("/api/v1/reviews").header("X-User-Id", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reviews")).andExpect(status().isUnauthorized());
    }
}
