package ma.medvision.review.exception;

/** 400 : par exemple CORRIGER sans masque (UC-03, variante 2a). */
public class DecisionInvalideException extends RuntimeException {
    public DecisionInvalideException(String message) {
        super(message);
    }
}
