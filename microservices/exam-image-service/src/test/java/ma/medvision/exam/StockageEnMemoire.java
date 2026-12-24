package ma.medvision.exam;

import ma.medvision.exam.storage.ObjetIntrouvableException;
import ma.medvision.exam.storage.StockageImages;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Faux stockage pour les tests rapides : une simple Map à la place de MinIO. */
public class StockageEnMemoire implements StockageImages {

    private final Map<String, byte[]> objets = new ConcurrentHashMap<>();

    @Override
    public void deposer(String objectKey, byte[] contenu, String typeMime) {
        objets.put(objectKey, contenu.clone());
    }

    @Override
    public byte[] lire(String objectKey) {
        byte[] contenu = objets.get(objectKey);
        if (contenu == null) {
            throw new ObjetIntrouvableException(objectKey);
        }
        return contenu.clone();
    }

    @Override
    public void supprimer(String objectKey) {
        objets.remove(objectKey);
    }

    public int nombreObjets() {
        return objets.size();
    }

    public void vider() {
        objets.clear();
    }
}
