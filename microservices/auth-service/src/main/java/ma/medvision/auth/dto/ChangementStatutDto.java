package ma.medvision.auth.dto;

import jakarta.validation.constraints.NotNull;

public record ChangementStatutDto(@NotNull Boolean actif) {
}
