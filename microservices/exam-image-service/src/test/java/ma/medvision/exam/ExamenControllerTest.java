package ma.medvision.exam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.medvision.exam.repository.ExamenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests de l'API REST : vraie base PostgreSQL (Testcontainers), stockage en mémoire à la place de MinIO,
 * requêtes HTTP simulées par MockMvc.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class ExamenControllerTest {

    private static final String UTILISATEUR = UUID.randomUUID().toString();
    /** Les en-têtes que la Gateway pose pour un radiologue connecté. */
    private static final HttpHeaders RADIOLOGUE = new HttpHeaders();

    static {
        RADIOLOGUE.add("X-User-Id", UTILISATEUR);
        RADIOLOGUE.add("X-User-Roles", "RADIOLOGUE");
    }
    private static final String META_BUSI = """
            {"jeuDonnees":"BUSI","modalite":"ECHOGRAPHIE","dateExamen":"2026-12-01",
             "commentaire":"examen fictif","metadonnees":{"site":"sein gauche","appareil":"echographe A"}}""";

    @Autowired MockMvc mvc;
    @Autowired ExamenRepository repository;
    @Autowired StockageEnMemoire stockage;
    @Autowired ObjectMapper json;

    @BeforeEach
    void toutVider() {
        repository.deleteAll();
        stockage.vider();
    }

    // ---------- outils ----------

    private MockMultipartHttpServletRequestBuilder envoi(byte[] image, String nomFichier, String typeFichier, String meta) {
        MockMultipartHttpServletRequestBuilder requete = multipart("/api/v1/exams");
        requete.file(new MockMultipartFile("image", nomFichier, typeFichier, image));
        requete.file(new MockMultipartFile("metadonnees", "", MediaType.APPLICATION_JSON_VALUE,
                meta.getBytes(StandardCharsets.UTF_8)));
        return requete;
    }

    private JsonNode creerExamen(String meta) throws Exception {
        String corps = mvc.perform(envoi(Images.png(40, 30), "benign (1).png", "image/png", meta)
                        .headers(RADIOLOGUE))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corps);
    }

    private long nombreObjetsMinio() {
        return stockage.nombreObjets();
    }

    // ---------- POST /api/v1/exams ----------

    @Test
    void creeUnExamenAuStatutCree() throws Exception {
        long objetsAvant = nombreObjetsMinio();

        mvc.perform(envoi(Images.png(40, 30), "benign (1).png", "image/png", META_BUSI).headers(RADIOLOGUE))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/exams/")))
                .andExpect(jsonPath("$.statut").value("CREE"))
                .andExpect(jsonPath("$.reference").value(matchesPattern("EX-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.imageUri").value(matchesPattern("/api/v1/exams/.+/image")))
                .andExpect(jsonPath("$.largeur").value(40))
                .andExpect(jsonPath("$.hauteur").value(30))
                .andExpect(jsonPath("$.metadonnees.site").value("sein gauche"));

        assertThat(repository.count()).isEqualTo(1);
        assertThat(nombreObjetsMinio()).isEqualTo(objetsAvant + 1);
    }

    @Test
    void accepteAussiLeJpeg() throws Exception {
        mvc.perform(envoi(Images.jpeg(20, 20), "polype.jpg", "image/jpeg",
                        "{\"jeuDonnees\":\"KVASIR\",\"modalite\":\"COLOSCOPIE\"}").headers(RADIOLOGUE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jeuDonnees").value("KVASIR"));
    }

    @Test
    void refuseUnFormatNonImage415() throws Exception {
        mvc.perform(envoi("ceci n'est pas une image".getBytes(), "notes.txt", "text/plain", META_BUSI)
                        .headers(RADIOLOGUE))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.title").value("Format non pris en charge"))
                .andExpect(jsonPath("$.correlationId").exists());
        assertThat(repository.count()).isZero();
    }

    @Test
    void refuseUnFauxPngMemeSiLeClientDitImagePng() throws Exception {
        mvc.perform(envoi("GIF89a...".getBytes(), "faux.png", "image/png", META_BUSI).headers(RADIOLOGUE))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void refuseUnFichierTropGros413() throws Exception {
        byte[] lourd = Images.pngLourd(300);          // ~270 Ko, la limite de test est 50 Ko
        assertThat(lourd.length).isGreaterThan(50_000);

        mvc.perform(envoi(lourd, "gros.png", "image/png", META_BUSI).headers(RADIOLOGUE))
                .andExpect(status().isPayloadTooLarge());
        assertThat(repository.count()).isZero();
    }

    @Test
    void refuseUneMetadonneeIdentifiante422EtNeLaisseAucuneTrace() throws Exception {
        long objetsAvant = nombreObjetsMinio();
        String meta = """
                {"jeuDonnees":"BUSI","modalite":"ECHOGRAPHIE","metadonnees":{"site":"sein droit","Prénom":"Fatima"}}""";

        mvc.perform(envoi(Images.png(10, 10), "x.png", "image/png", meta).headers(RADIOLOGUE))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.champ").value("Prénom"));

        assertThat(repository.count()).isZero();                       // rien en base
        assertThat(nombreObjetsMinio()).isEqualTo(objetsAvant);        // rien dans MinIO
    }

    @Test
    void refuseSansUtilisateur401() throws Exception {
        mvc.perform(envoi(Images.png(10, 10), "x.png", "image/png", META_BUSI))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refuseSansJeuDeDonnees400() throws Exception {
        mvc.perform(envoi(Images.png(10, 10), "x.png", "image/png", "{\"modalite\":\"ECHOGRAPHIE\"}")
                        .headers(RADIOLOGUE))
                .andExpect(status().isBadRequest());
    }

    // ---------- lectures ----------

    @Test
    void listeAvecFiltreEtPagination() throws Exception {
        creerExamen(META_BUSI);
        creerExamen(META_BUSI);
        creerExamen("{\"jeuDonnees\":\"KVASIR\",\"modalite\":\"COLOSCOPIE\"}");

        mvc.perform(get("/api/v1/exams").headers(RADIOLOGUE).param("jeuDonnees", "BUSI").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].jeuDonnees").value("BUSI"));
    }

    @Test
    void litUnExamenEtSonImage() throws Exception {
        JsonNode cree = creerExamen(META_BUSI);
        String id = cree.get("examId").asText();

        mvc.perform(get("/api/v1/exams/{id}", id).headers(RADIOLOGUE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value(cree.get("reference").asText()))
                .andExpect(jsonPath("$.metadonnees.appareil").value("echographe A"));

        byte[] image = mvc.perform(get("/api/v1/exams/{id}/image", id).headers(RADIOLOGUE))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(image).isEqualTo(Images.png(40, 30));
    }

    @Test
    void examenInconnu404() throws Exception {
        mvc.perform(get("/api/v1/exams/{id}", UUID.randomUUID()).headers(RADIOLOGUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // ---------- DELETE ----------

    @Test
    void supprimeLExamenEtSonImage() throws Exception {
        String id = creerExamen(META_BUSI).get("examId").asText();
        long objetsAvant = nombreObjetsMinio();

        mvc.perform(delete("/api/v1/exams/{id}", id).headers(RADIOLOGUE)).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/exams/{id}", id).headers(RADIOLOGUE)).andExpect(status().isNotFound());
        assertThat(nombreObjetsMinio()).isEqualTo(objetsAvant - 1);
    }
}
