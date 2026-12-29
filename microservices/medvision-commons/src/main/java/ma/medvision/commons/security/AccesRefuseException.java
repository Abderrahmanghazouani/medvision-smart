package ma.medvision.commons.security;

/** 403 : l'utilisateur est connu, mais son rôle ne permet pas cette action. */
public class AccesRefuseException extends RuntimeException {
    public AccesRefuseException(String message) {
        super(message);
    }
}
