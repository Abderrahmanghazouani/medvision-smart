package ma.medvision.exam.storage;

import io.minio.*;
import io.minio.errors.ErrorResponseException;
import ma.medvision.exam.config.MinioProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * L'implémentation réelle de StockageImages : elle parle à MinIO.
 * C'est la seule classe du service qui connaît la bibliothèque MinIO.
 */
@Component
public class StockageMinio implements StockageImages {

    private static final Logger log = LoggerFactory.getLogger(StockageMinio.class);

    private final MinioClient minio;
    private final String bucket;

    public StockageMinio(MinioClient minio, MinioProperties props) {
        this.minio = minio;
        this.bucket = props.bucketImages();
    }

    /** Au démarrage : crée le bucket "images" s'il n'existe pas encore. */
    @EventListener(ApplicationReadyEvent.class)
    public void creerBucketSiAbsent() {
        try {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("Bucket MinIO '{}' créé", bucket);
            }
        } catch (Exception e) {
            // On ne bloque pas le démarrage : MinIO peut arriver un peu plus tard
            log.warn("MinIO injoignable au démarrage ({}), le bucket sera vérifié au premier dépôt", e.getMessage());
        }
    }

    @Override
    public void deposer(String objectKey, byte[] contenu, String typeMime) {
        try (InputStream flux = new ByteArrayInputStream(contenu)) {
            creerBucketSiAbsent();
            minio.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(flux, contenu.length, -1)
                    .contentType(typeMime)
                    .build());
        } catch (Exception e) {
            throw new StockageIndisponibleException("Dépôt de l'image impossible dans MinIO", e);
        }
    }

    @Override
    public byte[] lire(String objectKey) {
        try (InputStream flux = minio.getObject(GetObjectArgs.builder().bucket(bucket).object(objectKey).build())) {
            return flux.readAllBytes();
        } catch (ErrorResponseException e) {
            if ("NoSuchKey".equals(e.errorResponse().code())) {
                throw new ObjetIntrouvableException(objectKey);
            }
            throw new StockageIndisponibleException("Lecture de l'image impossible dans MinIO", e);
        } catch (Exception e) {
            throw new StockageIndisponibleException("Lecture de l'image impossible dans MinIO", e);
        }
    }

    @Override
    public void supprimer(String objectKey) {
        try {
            minio.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build());
        } catch (Exception e) {
            // L'examen est déjà supprimé en base : on note le problème sans faire échouer la requête
            log.warn("Objet MinIO '{}' non supprimé : {}", objectKey, e.getMessage());
        }
    }
}
