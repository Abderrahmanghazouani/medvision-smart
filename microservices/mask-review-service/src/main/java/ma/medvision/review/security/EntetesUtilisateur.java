package ma.medvision.review.security;

import jakarta.servlet.http.HttpServletRequest;
import ma.medvision.review.exception.NonAuthentifieException;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Lit l'utilisateur dans les en-têtes posés par la Gateway (EntetesUtilisateurFilter d'Abderrahman). */
public final class EntetesUtilisateur {

    public static final String X_USER_ID = "X-User-Id";
    public static final String X_USER_ROLES = "X-User-Roles";
    /** Où l'intercepteur range l'utilisateur pour le reste de la requête. */
    public static final String ATTRIBUT = EntetesUtilisateur.class.getName();

    private EntetesUtilisateur() {
    }

    public static Utilisateur lire(HttpServletRequest requete) {
        String id = requete.getHeader(X_USER_ID);
        if (id == null || id.isBlank()) {
            throw new NonAuthentifieException("En-tête " + X_USER_ID + " absent : utilisateur inconnu");
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(id.trim());
        } catch (IllegalArgumentException e) {
            throw new NonAuthentifieException("En-tête " + X_USER_ID + " invalide");
        }
        return new Utilisateur(uuid, roles(requete.getHeader(X_USER_ROLES)));
    }

    /** "RADIOLOGUE,ADMIN" -> {RADIOLOGUE, ADMIN}. Un rôle inconnu est ignoré. */
    static Set<Role> roles(String valeur) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        if (valeur == null) {
            return roles;
        }
        Arrays.stream(valeur.split(","))
                .map(String::trim)
                .map(r -> r.startsWith("ROLE_") ? r.substring(5) : r)
                .forEach(r -> Arrays.stream(Role.values())
                        .filter(connu -> connu.name().equalsIgnoreCase(r))
                        .forEach(roles::add));
        return roles;
    }
}
