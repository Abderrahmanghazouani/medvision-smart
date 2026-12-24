package ma.medvision.review.exception;

/** 409 : la revue a changé depuis que le radiologue l'a ouverte, ou aucun masque n'est encore validé. */
public class ConflitRevueException extends RuntimeException {
    public ConflitRevueException(String message) {
        super(message);
    }
}
