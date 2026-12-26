package ma.medvision.review.repository;

import ma.medvision.review.entity.Revue;
import ma.medvision.review.entity.StatutRevue;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface RevueRepository extends JpaRepository<Revue, UUID> {

    boolean existsBySegmentationId(UUID segmentationId);

    /** Filtres facultatifs : un paramètre null ne filtre pas. */
    @Query("""
            SELECT r FROM Revue r
            WHERE (:statut IS NULL OR r.statut = :statut)
              AND (:examId IS NULL OR r.examId = :examId)
            """)
    Page<Revue> rechercher(@Param("statut") StatutRevue statut, @Param("examId") UUID examId, Pageable pageable);
}
