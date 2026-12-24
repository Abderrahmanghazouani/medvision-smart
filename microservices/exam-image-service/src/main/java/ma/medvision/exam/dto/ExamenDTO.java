package ma.medvision.exam.dto;

import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.Modalite;
import ma.medvision.exam.entity.StatutExamen;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/** Réponse de POST /exams et de GET /exams/{id} (avec les métadonnées). */
public record ExamenDTO(
        UUID examId,
        String reference,
        JeuDonnees jeuDonnees,
        Modalite modalite,
        LocalDate dateExamen,
        String commentaire,
        StatutExamen statut,
        String imageUri,
        int largeur,
        int hauteur,
        Instant dateCreation,
        Map<String, String> metadonnees
) {
}
