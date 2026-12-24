package ma.medvision.review.mapper;

import ma.medvision.review.dto.DecisionDTO;
import ma.medvision.review.dto.RevueDTO;
import ma.medvision.review.entity.Decision;
import ma.medvision.review.entity.Revue;

/** Entité -> DTO : on ne renvoie jamais l'entité JPA directement. */
public final class RevueMapper {

    private RevueMapper() {
    }

    public static DecisionDTO versDto(Decision d) {
        return new DecisionDTO(d.getId(), d.getVersion(), d.getType().statutRevue(), d.getType(),
                d.getCommentaire(), d.getAuteurId(), d.getDate(), d.getMasqueCorrige() != null);
    }

    public static RevueDTO versDto(Revue r) {
        return new RevueDTO(r.getId(), r.getSegmentationId(), r.getExamId(), r.getModele(), r.getMasqueSourceUrl(),
                r.getStatut(), r.getDateCreation(), r.getDateDerniereDecision(), r.getVerrou(),
                r.derniereDecision().map(RevueMapper::versDto).orElse(null));
    }
}
