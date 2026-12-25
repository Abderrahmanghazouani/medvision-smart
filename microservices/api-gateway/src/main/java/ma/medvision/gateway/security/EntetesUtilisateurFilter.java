package ma.medvision.gateway.security;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Transmet l'identité vérifiée aux services, par des en-têtes :
 * - X-User-Id    : le "sub" du JWT (identifiant de l'utilisateur) ;
 * - X-User-Roles : ses rôles, séparés par des virgules ;
 * - X-Correlation-Id : un identifiant pour suivre la requête dans tous les logs.
 *
 * Sécurité : tout X-User-Id envoyé par le client est SUPPRIMÉ d'abord,
 * sinon n'importe qui pourrait se faire passer pour un autre utilisateur.
 */
@Component
public class EntetesUtilisateurFilter implements GlobalFilter, Ordered {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String CORRELATION_ID = "X-Correlation-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(p -> ((JwtAuthenticationToken) p).getToken())
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())                  // requête publique : pas de JWT
                .flatMap(jwt -> chain.filter(avecEntetes(exchange, jwt.orElse(null))));
    }

    private ServerWebExchange avecEntetes(ServerWebExchange exchange, Jwt jwt) {
        String correlation = exchange.getRequest().getHeaders().getFirst(CORRELATION_ID);
        String idCorrelation = correlation != null ? correlation : UUID.randomUUID().toString();

        ServerHttpRequest requete = exchange.getRequest().mutate().headers(entetes -> {
            entetes.remove(USER_ID);                    // jamais confiance au client
            entetes.remove(USER_ROLES);
            entetes.set(CORRELATION_ID, idCorrelation);
            if (jwt != null) {
                entetes.set(USER_ID, jwt.getSubject());
                List<String> roles = jwt.getClaimAsStringList("roles");
                if (roles != null) {
                    entetes.set(USER_ROLES, String.join(",", roles));
                }
            }
        }).build();
        return exchange.mutate().request(requete).build();
    }

    /** S'exécute avant le routage vers le service (filtre global, ordre faible). */
    @Override
    public int getOrder() {
        return 0;
    }
}
