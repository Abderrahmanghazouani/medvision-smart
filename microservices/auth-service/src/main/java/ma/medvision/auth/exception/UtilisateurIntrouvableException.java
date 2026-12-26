package ma.medvision.auth.exception;

import java.util.UUID;

public class UtilisateurIntrouvableException extends RuntimeException {
    public UtilisateurIntrouvableException(UUID id) {
        super("Utilisateur introuvable : " + id + ".");
    }
}
