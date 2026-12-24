package ma.medvision.exam.config;

import io.minio.MinioClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Crée UN client MinIO partagé par tout le service. */
@Configuration
@EnableConfigurationProperties({MinioProperties.class, TeleversementProperties.class})
public class MinioConfig {

    @Bean
    MinioClient minioClient(MinioProperties props) {
        return MinioClient.builder()
                .endpoint(props.endpoint())
                .credentials(props.accessKey(), props.secretKey())
                .build();
    }
}
