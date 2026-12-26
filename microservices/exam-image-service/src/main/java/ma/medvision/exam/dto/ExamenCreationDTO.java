package ma.medvision.exam.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.Modalite;

import java.time.LocalDate;
import java.util.Map;

/**
 * La partie JSON "metadonnees" du formulaire multipart de POST /api/v1/exams.
 * Exemple : {"jeuDonnees":"BUSI","modalite":"ECHOGRAPHIE","metadonnees":{"site":"sein gauche"}}
 */
public record ExamenCreationDTO(
        @NotNull JeuDonnees jeuDonnees,
        @NotNull Modalite modalite,
        @PastOrPresent LocalDate dateExamen,
        @Size(max = 500) String commentaire,
        Map<String, String> metadonnees
) {
}
