package ma.medvision.auth;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Démarre toute l'application : il faut PostgreSQL, Consul et les variables
 * d'environnement. Désactivé tant qu'on n'a pas Testcontainers (étape Jenkins).
 * Les règles métier sont couvertes par les tests unitaires du paquetage service.
 */
@SpringBootTest
@Disabled("Test d'intégration : nécessite PostgreSQL et Consul (à faire avec Testcontainers)")
class AuthServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
