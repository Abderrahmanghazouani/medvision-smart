package ma.medvision.exam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Lit le bloc medvision.minio.* d'application.yml dans un objet Java typé. */
@ConfigurationProperties(prefix = "medvision.minio")
public record MinioProperties(String endpoint, String accessKey, String secretKey, String bucketImages) {
}
