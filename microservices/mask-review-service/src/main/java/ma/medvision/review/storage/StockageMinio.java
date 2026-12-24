package ma.medvision.review.storage;

import io.minio.*;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import ma.medvision.review.config.MinioProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/** L'implémentation réelle : la seule classe du service qui connaît MinIO. */
@Component
public class StockageMinio implements StockageMasques {

    private static final Logger log = LoggerFactory.getLogger(StockageMinio.class);

    private final MinioClient minio;
    private final String bucket;
    private final int dureeUrlHeures;

    public StockageMinio(MinioClient minio, MinioProperties props) {
        this.minio = minio;
        this.bucket = props.bucketMasques();
        this.dureeUrlHeures = props.dureeUrlHeures();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void creerBucketSiAbsent() {
        try {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("Bucket MinIO '{}' créé", bucket);
            }
        } catch (Exception e) {
            log.warn("MinIO injoignable au démarrage ({}), le bucket sera vérifié au premier dépôt", e.getMessage());
        }
    }

    @Override
    public void deposer(String objectKey, byte[] contenu) {
        try (InputStream flux = new ByteArrayInputStream(contenu)) {
            creerBucketSiAbsent();
            minio.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
                    .stream(flux, contenu.length, -1).contentType("image/png").build());
        } catch (Exception e) {
            throw new StockageIndisponibleException("Dépôt du masque impossible dans MinIO", e);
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
            throw new StockageIndisponibleException("Lecture du masque impossible dans MinIO", e);
        } catch (Exception e) {
            throw new StockageIndisponibleException("Lecture du masque impossible dans MinIO", e);
        }
    }

    @Override
    public void supprimer(String objectKey) {
        try {
            minio.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build());
        } catch (Exception e) {
            log.warn("Objet MinIO '{}' non supprimé : {}", objectKey, e.getMessage());
        }
    }

    @Override
    public String urlSignee(String objectKey) {
        try {
            return minio.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET).bucket(bucket).object(objectKey)
                    .expiry(dureeUrlHeures, TimeUnit.HOURS).build());
        } catch (Exception e) {
            throw new StockageIndisponibleException("URL signée impossible à créer", e);
        }
    }
}
