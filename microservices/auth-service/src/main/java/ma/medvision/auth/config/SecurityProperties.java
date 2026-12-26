package ma.medvision.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Paramètres de sécurité lus dans application.yml (préfixe medvision.security).
 * Un record = une configuration typée et immuable, au lieu de @Value partout.
 */
@ConfigurationProperties(prefix = "medvision.security")
public record SecurityProperties(
        String issuer,                    // émetteur écrit dans le JWT ("iss")
        Duration accessTokenValidity,     // 15 min
        Duration refreshTokenValidity,    // 7 jours
        int maxEchecs,                    // échecs avant blocage
        Duration dureeBlocage) {          // durée du blocage
}
