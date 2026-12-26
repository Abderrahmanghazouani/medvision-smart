package ma.medvision.auth.dto;

import ma.medvision.auth.entity.Utilisateur;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Ce qu'on montre d'un utilisateur : jamais le hachage du mot de passe. */
public record UtilisateurDto(
        UUID id,
        String email,
        String nomAffiche,
        boolean actif,
        List<String> roles,
        Instant dateCreation,
        Instant derniereConnexion) {

    public static UtilisateurDto depuis(Utilisateur u) {
        return new UtilisateurDto(u.getId(), u.getEmail(), u.getNomAffiche(), u.isActif(),
                u.getRoles().stream().map(r -> r.getNom().name()).sorted().toList(),
                u.getDateCreation(), u.getDerniereConnexion());
    }
}
