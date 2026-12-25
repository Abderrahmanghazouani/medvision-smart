package ma.medvision.auth.dto;

import java.util.List;

/** TokenResponse du dossier de conception : {accessToken, refreshToken, expiresIn, roles}. */
public record ReponseJetons(
        String accessToken,
        String refreshToken,
        long expiresIn,                   // durée de validité du JWT, en secondes
        List<String> roles) {
}
