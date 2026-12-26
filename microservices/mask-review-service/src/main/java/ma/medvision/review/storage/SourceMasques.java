package ma.medvision.review.storage;

/** Lit le masque d'origine produit par l'IA, à partir de l'URL reçue dans segmentation.terminee. */
public interface SourceMasques {

    byte[] lire(String url);
}
