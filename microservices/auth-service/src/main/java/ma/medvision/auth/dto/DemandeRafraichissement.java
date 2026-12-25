package ma.medvision.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record DemandeRafraichissement(@NotBlank String refreshToken) {
}
