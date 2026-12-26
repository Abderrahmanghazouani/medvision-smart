package ma.medvision.gateway.security;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Transmet l'identité de l'utilisateur aux microservices.
 * 1. Supprime les en-têtes X-User-* envoyés par le client (sinon il pourrait se faire passer pour un autre).
 * 2. Ajoute X-User-Id (sub du JWT) et X-User-Roles (claim roles) quand le JWT est valide.
 * 3. Ajoute un X-Correlation-Id pour suivre une requête d'un service à l'autre.
 *
 * Les en-têtes de la requête reçue sont en lecture seule en WebFlux :
 * on travaille donc sur une copie, exposée via un ServerHttpRequestDecorator.
 */
@Component
public class EntetesUtilisateurFilter implements GlobalFilter, Ordered {

    public static final String X_USER_ID = "X-User-Id";
    public static final String X_USER_ROLES = "X-User-Roles";
    public static final String X_CORRELATION_ID = "X-Correlation-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(auth -> chain.filter(avecEntetes(exchange, auth)));
    }

    private ServerWebExchange avecEntetes(ServerWebExchange exchange, Optional<JwtAuthenticationToken> auth) {
        // Copie modifiable des en-têtes d'origine
        HttpHeaders entetes = new HttpHeaders();
        entetes.putAll(exchange.getRequest().getHeaders());

        entetes.remove(X_USER_ID);
        entetes.remove(X_USER_ROLES);
        if (!entetes.containsKey(X_CORRELATION_ID)) {
            entetes.set(X_CORRELATION_ID, UUID.randomUUID().toString());
        }

        auth.ifPresent(a -> {
            entetes.set(X_USER_ID, a.getToken().getSubject());
            List<String> roles = a.getToken().getClaimAsStringList("roles");
            if (roles != null && !roles.isEmpty()) {
                entetes.set(X_USER_ROLES, String.join(",", roles));
            }
        });

        ServerHttpRequest requete = new ServerHttpRequestDecorator(exchange.getRequest()) {
            @Override
            public HttpHeaders getHeaders() {
                return entetes;
            }
        };
        return exchange.mutate().request(requete).build();
    }

    @Override
    public int getOrder() {
        return 0;
    }
}