package ma.medvision.review.storage;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;

/**
 * Télécharge le masque d'origine par son URL signée MinIO (patron « claim check » :
 * l'événement contient l'adresse du masque, pas le masque lui-même).
 */
@Component
public class SourceMasquesHttp implements SourceMasques {

    private final RestClient http;

    public SourceMasquesHttp(RestClient http) {
        this.http = http;
    }

    @Override
    public byte[] lire(String url) {
        try {
            byte[] contenu = http.get().uri(URI.create(url)).retrieve().body(byte[].class);
            if (contenu == null) {
                throw new StockageIndisponibleException("Masque d'origine vide", null);
            }
            return contenu;
        } catch (RestClientException | IllegalArgumentException e) {
            // URL expirée (signée 24 h) ou MinIO arrêté
            throw new StockageIndisponibleException("Masque d'origine illisible : " + e.getMessage(), e);
        }
    }
}
