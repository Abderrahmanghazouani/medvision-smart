package ma.medvision.commons.security;

import java.util.Set;
import java.util.UUID;

/**
 * L'utilisateur qui fait la requête, tel que la Gateway l'a reconnu dans le JWT :
 * X-User-Id (son identifiant) et X-User-Roles (ses rôles, séparés par des virgules).
 */
public record Utilisateur(UUID id, Set<Role> roles) {

    public boolean a(Role role) {
        return roles.contains(role);
    }
}
