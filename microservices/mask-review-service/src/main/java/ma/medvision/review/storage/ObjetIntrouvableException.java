package ma.medvision.review.storage;

public class ObjetIntrouvableException extends RuntimeException {
    public ObjetIntrouvableException(String objectKey) {
        super("Objet absent du stockage : " + objectKey);
    }
}
