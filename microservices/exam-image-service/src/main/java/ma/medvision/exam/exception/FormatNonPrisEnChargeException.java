package ma.medvision.exam.exception;

/** UC-01 variante 2a : ni PNG ni JPEG -> 415. */
public class FormatNonPrisEnChargeException extends RuntimeException {
    public FormatNonPrisEnChargeException(String message) {
        super(message);
    }
}
