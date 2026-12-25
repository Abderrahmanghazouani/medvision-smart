package ma.medvision.auth.repository;

import ma.medvision.auth.entity.JetonRafraichissement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface JetonRafraichissementRepository extends JpaRepository<JetonRafraichissement, UUID> {

    Optional<JetonRafraichissement> findByValeurHash(String valeurHash);

    /** Révoque tous les jetons actifs d'un utilisateur (désactivation, vol détecté). */
    @Modifying
    @Query("update JetonRafraichissement j set j.revoque = true "
            + "where j.utilisateur.id = :utilisateurId and j.revoque = false")
    int revoquerTous(@Param("utilisateurId") UUID utilisateurId);
}
