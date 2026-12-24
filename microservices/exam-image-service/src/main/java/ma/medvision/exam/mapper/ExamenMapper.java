package ma.medvision.exam.mapper;

import ma.medvision.exam.dto.ExamenDTO;
import ma.medvision.exam.dto.ExamenResumeDTO;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.Metadonnee;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Entité -> DTO. On ne renvoie JAMAIS l'entité JPA directement :
 * ainsi on peut changer la base sans casser l'API.
 */
public final class ExamenMapper {

    private ExamenMapper() {
    }

    public static String imageUri(Examen examen) {
        return "/api/v1/exams/" + examen.getId() + "/image";
    }

    public static ExamenDTO versDto(Examen e) {
        Map<String, String> metadonnees = new LinkedHashMap<>();
        for (Metadonnee m : e.getMetadonnees()) {
            metadonnees.put(m.getCle(), m.getValeur());
        }
        return new ExamenDTO(e.getId(), e.getReference(), e.getJeuDonnees(), e.getModalite(),
                e.getDateExamen(), e.getCommentaire(), e.getStatut(), imageUri(e),
                e.getImage().getLargeur(), e.getImage().getHauteur(), e.getDateCreation(), metadonnees);
    }

    public static ExamenResumeDTO versResume(Examen e) {
        return new ExamenResumeDTO(e.getId(), e.getReference(), e.getJeuDonnees(), e.getModalite(),
                e.getStatut(), e.getDateCreation());
    }
}
