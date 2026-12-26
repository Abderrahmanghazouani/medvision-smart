package ma.medvision.exam.exception;

/** UC-01 variante 3a : une métadonnée identifie un patient -> 422, avec le nom du champ refusé. */
public class MetadonneeIdentifianteException extends RuntimeException {

    private final String champ;

    public MetadonneeIdentifianteException(String champ) {
        super("La métadonnée « " + champ + " » identifie un patient : seules des données fictives sont acceptées");
        this.champ = champ;
    }

    public String getChamp() {
        return champ;
    }
}
