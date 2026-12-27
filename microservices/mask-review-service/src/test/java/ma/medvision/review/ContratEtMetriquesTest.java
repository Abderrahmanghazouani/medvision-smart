package ma.medvision.review;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Le contrat OpenAPI et les métriques Prometheus sont publiés, sans en-têtes d'utilisateur. */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability   // les tests Spring coupent l'export des métriques par défaut
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class ContratEtMetriquesTest {

    @Autowired MockMvc mvc;

    @Test
    void contratOpenApiPublie() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("mask-review-service"))
                .andExpect(jsonPath("$.paths['/api/v1/reviews']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.roles.name").value("X-User-Roles"));
    }

    @Test
    void pageSwaggerAccessible() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void metriquesPrometheusPubliees() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")))
                .andExpect(content().string(containsString("application=\"mask-review-service\"")));
    }
}
