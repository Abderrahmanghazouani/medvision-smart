package ma.medvision.exam.exception;

import java.util.UUID;

/** 404 */
public class ExamenIntrouvableException extends RuntimeException {
    public ExamenIntrouvableException(UUID id) {
        super("Aucun examen avec l'identifiant " + id);
    }
}
