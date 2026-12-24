package ma.medvision.review.entity;

/** Ce que le radiologue décide, et le statut de revue qui en découle. */
public enum TypeDecision {
    VALIDER(StatutRevue.VALIDEE),
    CORRIGER(StatutRevue.CORRIGEE),
    REJETER(StatutRevue.REJETEE);

    private final StatutRevue statutRevue;

    TypeDecision(StatutRevue statutRevue) {
        this.statutRevue = statutRevue;
    }

    public StatutRevue statutRevue() {
        return statutRevue;
    }

    /** VALIDER et CORRIGER publient masque.valide ; REJETER est seulement historisé. */
    public boolean publieMasqueValide() {
        return this != REJETER;
    }
}
