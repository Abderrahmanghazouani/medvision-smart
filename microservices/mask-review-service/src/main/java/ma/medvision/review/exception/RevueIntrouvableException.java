package ma.medvision.review.exception;

import java.util.UUID;

public class RevueIntrouvableException extends RuntimeException {
    public RevueIntrouvableException(UUID id) {
        super("Aucune revue avec l'identifiant " + id);
    }
}
