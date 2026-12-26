package ma.medvision.auth.exception;

public class EmailDejaUtiliseException extends RuntimeException {
    public EmailDejaUtiliseException(String email) {
        super("Un compte existe déjà avec l'e-mail " + email + ".");
    }
}
