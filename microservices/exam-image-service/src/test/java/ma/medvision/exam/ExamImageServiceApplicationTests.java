package ma.medvision.exam;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Le service démarre : Flyway crée le schéma et Hibernate le valide (ddl-auto: validate). */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class ExamImageServiceApplicationTests {

    @Test
    void contextLoads() {
    }

}
