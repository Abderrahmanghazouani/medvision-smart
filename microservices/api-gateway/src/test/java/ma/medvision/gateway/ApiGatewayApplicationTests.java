package ma.medvision.gateway;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/** Démarre toute la Gateway : nécessite Consul. Désactivé jusqu'aux tests d'intégration. */
@SpringBootTest
@Disabled("Test d'intégration : nécessite Consul (à faire avec Testcontainers)")
class ApiGatewayApplicationTests {

    @Test
    void contextLoads() {
    }
}
