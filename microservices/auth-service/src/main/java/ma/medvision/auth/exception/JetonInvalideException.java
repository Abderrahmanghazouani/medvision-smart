package ma.medvision.auth.exception;

public class JetonInvalideException extends RuntimeException {
    public JetonInvalideException() {
        super("Jeton de rafraîchissement invalide, expiré ou révoqué.");
    }
}
