package ma.medvision.review;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Le service démarre : Flyway crée review_db et Hibernate la valide. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class MaskReviewServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
