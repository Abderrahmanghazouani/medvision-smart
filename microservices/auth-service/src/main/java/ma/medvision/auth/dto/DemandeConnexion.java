package ma.medvision.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** LoginRequest du dossier de conception : {email, motDePasse}. */
public record DemandeConnexion(
        @NotBlank @Email String email,
        @NotBlank String motDePasse) {
}
