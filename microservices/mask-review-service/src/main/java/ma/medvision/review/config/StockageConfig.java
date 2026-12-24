package ma.medvision.review.config;

import io.minio.MinioClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(MinioProperties.class)
public class StockageConfig {

    @Bean
    MinioClient minioClient(MinioProperties props) {
        return MinioClient.builder()
                .endpoint(props.endpoint())
                .credentials(props.accessKey(), props.secretKey())
                .region("us-east-1")   // région fixe : MinIO n'a pas besoin de la deviner (pas d'appel réseau en plus)
                .build();
    }

    /** Client HTTP pour télécharger le masque d'origine (URL signée envoyée par segmentation-service). */
    @Bean
    RestClient restClient(RestClient.Builder builder) {
        return builder.build();
    }
}
