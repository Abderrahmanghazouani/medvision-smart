package ma.medvision.review.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.messages.ErrorResponse;
import ma.medvision.review.config.MinioProperties;
import okhttp3.Headers;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * StockageMinio avec un client MinIO simulé : chaque cas d'erreur est traduit en exception métier.
 * (Le test avec un vrai MinIO, StockageMinioTest, ne tourne que sur demande.)
 */
class StockageMinioSimuleTest {

    private final MinioClient minio = mock(MinioClient.class);
    private final StockageMinio stockage = new StockageMinio(minio, new MinioProperties("http://minio", "u", "p", "masks", 24));

    private static ErrorResponseException erreurMinio(String code) {
        ErrorResponse reponse = mock(ErrorResponse.class);
        when(reponse.code()).thenReturn(code);
        ErrorResponseException e = mock(ErrorResponseException.class);
        when(e.errorResponse()).thenReturn(reponse);
        return e;
    }

    @Test
    void creeLeBucketAbsentAuDemarrage() throws Exception {
        when(minio.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);
        stockage.creerBucketSiAbsent();
        verify(minio).makeBucket(any(MakeBucketArgs.class));
    }

    @Test
    void neBloquePasLeDemarrageSiMinioEstInjoignable() throws Exception {
        when(minio.bucketExists(any(BucketExistsArgs.class))).thenThrow(new java.io.IOException("connexion refusée"));
        assertThatCode(stockage::creerBucketSiAbsent).doesNotThrowAnyException();
        verify(minio, never()).makeBucket(any());
    }

    @Test
    void deposeDansLeBucket() throws Exception {
        when(minio.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        stockage.deposer("k.png", new byte[]{1, 2});
        ArgumentCaptor<PutObjectArgs> args = ArgumentCaptor.forClass(PutObjectArgs.class);
        verify(minio).putObject(args.capture());
        assertThat(args.getValue().object()).isEqualTo("k.png");
        assertThat(args.getValue().contentType()).isEqualTo("image/png");
    }

    @Test
    void depotImpossibleDonneStockageIndisponible() throws Exception {
        when(minio.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(minio.putObject(any(PutObjectArgs.class))).thenThrow(new java.io.IOException("disque plein"));
        assertThatThrownBy(() -> stockage.deposer("k.png", new byte[]{1, 2})).isInstanceOf(StockageIndisponibleException.class);
    }

    @Test
    void litLeContenu() throws Exception {
        when(minio.getObject(any(GetObjectArgs.class)))
                .thenReturn(new GetObjectResponse(Headers.of(), "b", "", "k.png", new ByteArrayInputStream(new byte[]{3, 4})));
        assertThat(stockage.lire("k.png")).containsExactly(3, 4);
    }

    @Test
    void objetAbsentDonneObjetIntrouvable() throws Exception {
        ErrorResponseException absent = erreurMinio("NoSuchKey");
        when(minio.getObject(any(GetObjectArgs.class))).thenThrow(absent);
        assertThatThrownBy(() -> stockage.lire("k.png")).isInstanceOf(ObjetIntrouvableException.class);
    }

    @Test
    void autresErreursDeLectureDonnentStockageIndisponible() throws Exception {
        ErrorResponseException refus = erreurMinio("AccessDenied");
        when(minio.getObject(any(GetObjectArgs.class))).thenThrow(refus, new java.io.IOException("réseau"));
        assertThatThrownBy(() -> stockage.lire("k.png")).isInstanceOf(StockageIndisponibleException.class);
        assertThatThrownBy(() -> stockage.lire("k.png")).isInstanceOf(StockageIndisponibleException.class);
    }

    @Test
    void suppressionSansErreurMemeSiMinioEchoue() throws Exception {
        stockage.supprimer("k.png");
        verify(minio).removeObject(any(RemoveObjectArgs.class));
        doThrow(new java.io.IOException("réseau")).when(minio).removeObject(any(RemoveObjectArgs.class));
        assertThatCode(() -> stockage.supprimer("k.png")).doesNotThrowAnyException();
    }

    @Test
    void urlSigneeOuStockageIndisponible() throws Exception {
        when(minio.getPresignedObjectUrl(any(io.minio.GetPresignedObjectUrlArgs.class)))
                .thenReturn("http://minio/masks/k.png?sig").thenThrow(new java.io.IOException("réseau"));
        assertThat(stockage.urlSignee("k.png")).startsWith("http://minio/masks/k.png");
        assertThatThrownBy(() -> stockage.urlSignee("k.png")).isInstanceOf(StockageIndisponibleException.class);
    }
}
