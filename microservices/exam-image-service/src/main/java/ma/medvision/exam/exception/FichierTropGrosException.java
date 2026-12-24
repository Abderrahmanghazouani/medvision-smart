package ma.medvision.exam.exception;

/** UC-01 variante 2b : plus de 10 Mo -> 413. */
public class FichierTropGrosException extends RuntimeException {
    public FichierTropGrosException(String message) {
        super(message);
    }
}
