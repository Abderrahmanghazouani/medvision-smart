package ma.medvision.exam.storage;

/** MinIO ne répond pas : l'API renverra 503. */
public class StockageIndisponibleException extends RuntimeException {
    public StockageIndisponibleException(String message, Throwable cause) {
        super(message, cause);
    }
}
