package ma.medvision.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import ma.medvision.auth.entity.NomRole;

import java.util.Set;

public record CreationUtilisateurDto(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String motDePasse,   // BCrypt ignore au-delà de 72 octets
        @NotBlank @Size(max = 100) String nomAffiche,
        @NotEmpty Set<NomRole> roles) {
}
