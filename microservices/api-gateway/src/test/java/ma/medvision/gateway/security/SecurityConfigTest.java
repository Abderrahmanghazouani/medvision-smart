package ma.medvision.gateway.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;

/**
 * Règles d'accès de la Gateway (SecurityConfig) : routes publiques, JWT exigé ailleurs,
 * /api/v1/users réservé aux ADMIN. Un faux contrôleur répond « ok » à la place des services ;
 * le décodeur de JWT est simulé (« Bearer admin » / « Bearer radio »).
 */
@WebFluxTest(controllers = SecurityConfigTest.FauxServices.class)
@AutoConfigureWebTestClient(timeout = "PT30S")   // machine Jenkins chargée (builds en parallèle) : 5 s par défaut, trop court
@Import({SecurityConfig.class, SecurityConfigTest.FauxServices.class})
class SecurityConfigTest {

    @RestController
    static class FauxServices {
        @PostMapping("/api/v1/auth/login") String login() { return "ok"; }
        @GetMapping("/api/v1/auth/jwks") String jwks() { return "ok"; }
        @GetMapping("/actuator/health") String sante() { return "ok"; }
        @GetMapping("/api/v1/users") String users() { return "ok"; }
        @GetMapping("/api/v1/exams") String exams() { return "ok"; }
    }

    @Autowired WebTestClient client;
    @MockBean ReactiveJwtDecoder decodeur;

    private static Jwt jwt(String role) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject("u-" + role).claim("roles", List.of(role))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
    }

    @BeforeEach
    void jetons() {
        when(decodeur.decode("admin")).thenReturn(Mono.just(jwt("ADMIN")));
        when(decodeur.decode("radio")).thenReturn(Mono.just(jwt("RADIOLOGUE")));
    }

    @Test
    void routesPubliquesSansJeton() {
        client.post().uri("/api/v1/auth/login").exchange().expectStatus().isOk();
        client.get().uri("/api/v1/auth/jwks").exchange().expectStatus().isOk();
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }

    @Test
    void sansJetonLeResteDonne401() {
        client.get().uri("/api/v1/exams").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void unJetonValideSuffitPourLesExamens() {
        client.get().uri("/api/v1/exams").header("Authorization", "Bearer radio").exchange().expectStatus().isOk();
    }

    @Test
    void usersReserveAuxAdmins() {
        client.get().uri("/api/v1/users").header("Authorization", "Bearer radio").exchange().expectStatus().isForbidden();
        client.get().uri("/api/v1/users").header("Authorization", "Bearer admin").exchange().expectStatus().isOk();
    }
}
