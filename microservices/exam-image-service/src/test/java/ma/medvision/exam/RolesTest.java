package ma.medvision.exam;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.medvision.exam.repository.ExamenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Droits par rôle (dossier d'architecture) : le RADIOLOGUE envoie et supprime SES examens,
 * l'ADMIN consulte et peut supprimer (demande de l'équipe, 26 déc.). Les en-têtes X-User-Id / X-User-Roles imitent ceux de la Gateway.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class RolesTest {

    private static final String META = "{\"jeuDonnees\":\"BUSI\",\"modalite\":\"ECHOGRAPHIE\"}";

    @Autowired MockMvc mvc;
    @Autowired ExamenRepository repository;
    @Autowired StockageEnMemoire stockage;
    @Autowired ObjectMapper json;

    @BeforeEach
    void vider() {
        repository.deleteAll();
        stockage.vider();
    }

    private MockMultipartHttpServletRequestBuilder envoi() {
        MockMultipartHttpServletRequestBuilder requete = multipart("/api/v1/exams");
        requete.file(new MockMultipartFile("image", "x.png", "image/png", Images.png(8, 8)));
        requete.file(new MockMultipartFile("metadonnees", "", MediaType.APPLICATION_JSON_VALUE,
                META.getBytes(StandardCharsets.UTF_8)));
        return requete;
    }

    private String creerPar(String radiologue) throws Exception {
        String corps = mvc.perform(envoi().header("X-User-Id", radiologue).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(corps).get("examId").asText();
    }

    @Test
    void unAdminNePeutPasEnvoyerDExamen403() throws Exception {
        mvc.perform(envoi().header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Rôle insuffisant"));
    }

    @Test
    void sansRoleDonne403EtSansIdentiteDonne401() throws Exception {
        mvc.perform(get("/api/v1/exams").header("X-User-Id", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/exams")).andExpect(status().isUnauthorized());
    }

    @Test
    void unAdminPeutConsulter() throws Exception {
        String id = creerPar(UUID.randomUUID().toString());
        String admin = UUID.randomUUID().toString();

        mvc.perform(get("/api/v1/exams").header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/exams/{id}", id).header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/exams/{id}/image", id).header("X-User-Id", admin).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk());
    }

    @Test
    void seulLAuteurParmiLesRadiologuesPeutSupprimer() throws Exception {
        String auteur = UUID.randomUUID().toString();
        String id = creerPar(auteur);

        // un autre radiologue : 403
        mvc.perform(delete("/api/v1/exams/{id}", id)
                        .header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isForbidden());
        // l'auteur : 204
        mvc.perform(delete("/api/v1/exams/{id}", id).header("X-User-Id", auteur).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isNoContent());
    }

    @Test
    void unAdminPeutSupprimerNImporteQuelExamen() throws Exception {
        String id = creerPar(UUID.randomUUID().toString());

        mvc.perform(delete("/api/v1/exams/{id}", id)
                        .header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/exams/{id}", id)
                        .header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isNotFound());
    }

    @Test
    void plusieursRolesEtFormatRoleAcceptes() throws Exception {
        mvc.perform(envoi().header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "ADMIN, ROLE_RADIOLOGUE"))
                .andExpect(status().isCreated());
    }

    @Test
    void kvasirSegEstAccepteCommeKvasir() throws Exception {
        MockMultipartHttpServletRequestBuilder requete = multipart("/api/v1/exams");
        requete.file(new MockMultipartFile("image", "p.png", "image/png", Images.png(8, 8)));
        requete.file(new MockMultipartFile("metadonnees", "", MediaType.APPLICATION_JSON_VALUE,
                "{\"jeuDonnees\":\"KVASIR_SEG\",\"modalite\":\"COLOSCOPIE\"}".getBytes(StandardCharsets.UTF_8)));
        mvc.perform(requete.header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "RADIOLOGUE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jeuDonnees").value("KVASIR"));

        mvc.perform(get("/api/v1/exams").param("jeuDonnees", "KVASIR_SEG")
                        .header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
