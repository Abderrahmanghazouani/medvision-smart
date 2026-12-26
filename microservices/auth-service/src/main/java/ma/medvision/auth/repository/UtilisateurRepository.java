package ma.medvision.auth.repository;

import ma.medvision.auth.entity.NomRole;
import ma.medvision.auth.entity.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Spring Data génère l'implémentation à partir du nom des méthodes. */
public interface UtilisateurRepository extends JpaRepository<Utilisateur, UUID> {

    Optional<Utilisateur> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRoles_Nom(NomRole nom);
}
