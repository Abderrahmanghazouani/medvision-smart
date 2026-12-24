package ma.medvision.exam.dto;

import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.Modalite;
import ma.medvision.exam.entity.StatutExamen;

import java.time.Instant;
import java.util.UUID;

/** Une ligne de la liste GET /exams (sans les métadonnées, pour rester léger). */
public record ExamenResumeDTO(
        UUID examId,
        String reference,
        JeuDonnees jeuDonnees,
        Modalite modalite,
        StatutExamen statut,
        Instant dateCreation
) {
}
