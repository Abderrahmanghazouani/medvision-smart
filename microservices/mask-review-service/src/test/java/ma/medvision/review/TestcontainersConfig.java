package ma.medvision.review;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

/**
 * Pour les tests : vrais PostgreSQL 16 et RabbitMQ 3.13 dans Docker,
 * et des faux en mémoire à la place de MinIO et du téléchargement du masque d'origine.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {
    // Conteneurs partagés par toutes les classes de tests (créés une seule fois par JVM)
    private static PostgreSQLContainer<?> pg;
    private static RabbitMQContainer rabbit;

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        if (pg == null) pg = new PostgreSQLContainer<>("postgres:16")
                .withStartupTimeout(Duration.ofMinutes(5));
        return pg;
    }

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitmq() {
        if (rabbit == null) rabbit = new RabbitMQContainer("rabbitmq:3.13-management")
                // CI chargée (builds en parallèle) : RabbitMQ peut dépasser les 60 s par défaut
                .withStartupTimeout(Duration.ofMinutes(5));
        return rabbit;
    }

    @Bean
    @Primary
    FauxStockage fauxStockage() {
        return new FauxStockage();
    }
}
