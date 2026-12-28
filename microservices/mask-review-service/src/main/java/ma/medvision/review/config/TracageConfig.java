package ma.medvision.review.config;

import io.micrometer.tracing.exporter.SpanExportingPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Traçage Zipkin (bonus BNF-08) : on n'envoie pas à Zipkin les appels techniques à /actuator
 * (contrôles de santé de Consul, lecture des métriques par Prometheus), sinon ils noient les vraies
 * requêtes. Ils restent comptés dans les métriques Prometheus.
 */
@Configuration
public class TracageConfig {

    @Bean
    SpanExportingPredicate ignorerActuator() {
        return span -> {
            String uri = span.getTags().getOrDefault("uri", span.getTags().getOrDefault("http.url", ""));
            return !uri.startsWith("/actuator");
        };
    }
}
