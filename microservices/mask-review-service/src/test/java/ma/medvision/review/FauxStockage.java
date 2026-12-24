package ma.medvision.review;

import ma.medvision.review.storage.ObjetIntrouvableException;
import ma.medvision.review.storage.SourceMasques;
import ma.medvision.review.storage.StockageMasques;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remplace MinIO pendant les tests : une Map. Joue aussi le rôle des masques d'origine
 * (les URL envoyées par segmentation-service), qu'on « publie » avec publierSource().
 */
public class FauxStockage implements StockageMasques, SourceMasques {

    private final Map<String, byte[]> objets = new ConcurrentHashMap<>();
    private final Map<String, byte[]> sources = new ConcurrentHashMap<>();

    @Override
    public void deposer(String objectKey, byte[] contenu) {
        objets.put(objectKey, contenu.clone());
    }

    @Override
    public byte[] lire(String cleOuUrl) {
        byte[] contenu = objets.containsKey(cleOuUrl) ? objets.get(cleOuUrl) : sources.get(cleOuUrl);
        if (contenu == null) {
            throw new ObjetIntrouvableException(cleOuUrl);
        }
        return contenu.clone();
    }

    @Override
    public void supprimer(String objectKey) {
        objets.remove(objectKey);
    }

    @Override
    public String urlSignee(String objectKey) {
        return "http://minio-test/reviewed-masks/" + objectKey + "?X-Amz-Signature=test";
    }

    public void publierSource(String url, byte[] contenu) {
        sources.put(url, contenu);
    }

    public boolean contient(String objectKey) {
        return objets.containsKey(objectKey);
    }
}
