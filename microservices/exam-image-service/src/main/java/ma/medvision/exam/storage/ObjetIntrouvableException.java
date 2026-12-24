package ma.medvision.exam.storage;

/** L'examen existe en base mais son fichier manque dans MinIO. */
public class ObjetIntrouvableException extends RuntimeException {
    public ObjetIntrouvableException(String objectKey) {
        super("Objet absent de MinIO : " + objectKey);
    }
}
