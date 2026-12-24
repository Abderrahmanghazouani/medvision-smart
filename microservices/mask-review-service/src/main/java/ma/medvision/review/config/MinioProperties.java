package ma.medvision.review.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bloc medvision.minio.* d'application.yml. */
@ConfigurationProperties(prefix = "medvision.minio")
public record MinioProperties(String endpoint, String accessKey, String secretKey, String bucketMasques,
                              int dureeUrlHeures) {
}
