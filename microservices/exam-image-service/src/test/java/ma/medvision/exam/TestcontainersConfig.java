package ma.medvision.exam;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

/**
 * Pour les tests :
 * - un vrai PostgreSQL 16 dans Docker (@ServiceConnection branche spring.datasource.* tout seul) ;
 * - un vrai RabbitMQ 3.13 dans Docker (même image que docker-compose.yml) ;
 * - un stockage en mémoire à la place de MinIO (@Primary : il passe avant StockageMinio).
 * Le vrai MinIO est testé à part, dans StockageMinioTest.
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
    StockageEnMemoire stockageEnMemoire() {
        return new StockageEnMemoire();
    }
}
