package ma.medvision.review.storage;

/** Bucket reviewed-masks : les masques corrigés par les radiologues. */
public interface StockageMasques {

    void deposer(String objectKey, byte[] contenu);

    /** @throws ObjetIntrouvableException si l'objet n'existe pas */
    byte[] lire(String objectKey);

    void supprimer(String objectKey);

    /** URL de lecture signée, valable un temps limité (mise dans l'événement masque.valide). */
    String urlSignee(String objectKey);
}
