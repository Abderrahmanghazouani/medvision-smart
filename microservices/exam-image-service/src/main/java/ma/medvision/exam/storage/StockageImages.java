package ma.medvision.exam.storage;

/**
 * Paquetage storage : le reste du service ne connaît que ces trois actions.
 * L'implémentation réelle est StockageMinio ; les tests peuvent en fournir une autre (en mémoire).
 */
public interface StockageImages {

    void deposer(String objectKey, byte[] contenu, String typeMime);

    /** @throws ObjetIntrouvableException si l'objet n'existe pas */
    byte[] lire(String objectKey);

    void supprimer(String objectKey);
}
