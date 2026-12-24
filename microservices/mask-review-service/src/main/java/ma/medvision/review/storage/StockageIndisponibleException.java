package ma.medvision.review.storage;

/** MinIO (ou le masque d'origine) ne répond pas : l'API renverra 503. */
public class StockageIndisponibleException extends RuntimeException {
    public StockageIndisponibleException(String message, Throwable cause) {
        super(message, cause);
    }
}
