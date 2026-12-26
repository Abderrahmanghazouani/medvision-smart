package ma.medvision.exam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Limites du téléversement (medvision.televersement.*). */
@ConfigurationProperties(prefix = "medvision.televersement")
public record TeleversementProperties(long tailleMaxOctets) {
}
