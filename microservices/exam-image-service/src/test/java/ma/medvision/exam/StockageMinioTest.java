package ma.medvision.exam;

import io.minio.MinioClient;
import ma.medvision.exam.config.MinioProperties;
import ma.medvision.exam.storage.ObjetIntrouvableException;
import ma.medvision.exam.storage.StockageMinio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test du vrai MinIO (même image que docker-compose.yml).
 * Il est lancé seulement sur demande, car il télécharge l'image MinIO :
 *     mvn test -Dtests.minio=true
 */
@Testcontainers
@EnabledIfSystemProperty(named = "tests.minio", matches = "true")
class StockageMinioTest {

    @Container
    static final MinIOContainer MINIO = new MinIOContainer(
            DockerImageName.parse("cgr.dev/chainguard/minio:latest").asCompatibleSubstituteFor("minio/minio"))
            .withCreateContainerCmdModifier(cmd -> cmd.withUser("0:0"));

    @Test
    void deposeLitEtSupprimeUneImage() {
        MinioProperties props = new MinioProperties(MINIO.getS3URL(), MINIO.getUserName(), MINIO.getPassword(), "images");
        MinioClient client = MinioClient.builder().endpoint(props.endpoint())
                .credentials(props.accessKey(), props.secretKey()).build();
        StockageMinio stockage = new StockageMinio(client, props);
        byte[] png = Images.png(12, 8);

        stockage.deposer("essai.png", png, "image/png");          // crée aussi le bucket "images"
        assertThat(stockage.lire("essai.png")).isEqualTo(png);

        stockage.supprimer("essai.png");
        assertThatThrownBy(() -> stockage.lire("essai.png")).isInstanceOf(ObjetIntrouvableException.class);
    }
}
