package ma.medvision.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class EntetesUtilisateurFilterTest {

    private final EntetesUtilisateurFilter filtre = new EntetesUtilisateurFilter();

    /** Chaîne factice qui retient la requête transmise au service. */
    private final AtomicReference<ServerWebExchange> transmise = new AtomicReference<>();
    private final GatewayFilterChain chaine = ex -> {
        transmise.set(ex);
        return Mono.empty();
    };

    @Test
    void ajouteLIdentiteDuJwtEtRemplaceUnXUserIdFalsifie() {
        Jwt jwt = Jwt.withTokenValue("jeton").header("alg", "RS256")
                .subject("11111111-1111-1111-1111-111111111111")
                .claim("roles", List.of("RADIOLOGUE"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(900))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/exams").header("X-User-Id", "pirate"));
        ServerWebExchange authentifie = exchange.mutate()
                .principal(Mono.<Principal>just(new JwtAuthenticationToken(jwt))).build();

        filtre.filter(authentifie, chaine).block();

        var entetes = transmise.get().getRequest().getHeaders();
        assertThat(entetes.getFirst("X-User-Id")).isEqualTo("11111111-1111-1111-1111-111111111111");
        assertThat(entetes.get("X-User-Id")).hasSize(1);
        assertThat(entetes.getFirst("X-User-Roles")).isEqualTo("RADIOLOGUE");
        assertThat(entetes.getFirst("X-Correlation-Id")).isNotBlank();
    }

    @Test
    void sansJwtLeXUserIdEnvoyeParLeClientEstSupprime() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login")
                        .header("X-User-Id", "pirate").header("X-Correlation-Id", "abc"));

        filtre.filter(exchange, chaine).block();

        var entetes = transmise.get().getRequest().getHeaders();
        assertThat(entetes.containsKey("X-User-Id")).isFalse();
        assertThat(entetes.getFirst("X-Correlation-Id")).isEqualTo("abc");     // conservé s'il existe
    }
}
