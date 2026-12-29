package ma.medvision.segmentation.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import okhttp3.Headers;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Stockage des masques dans MinIO, avec un client MinIO simulé (pas de serveur). */
class MaskStorageTest {

    private final MinioClient client = mock(MinioClient.class);
    private final MaskStorage stockage = new MaskStorage(client, "masks");

    private static GetObjectResponse reponse(byte[] contenu) {
        return new GetObjectResponse(Headers.of(), "b", "", "k", new ByteArrayInputStream(contenu));
    }

    @Test
    void creeLeBucketSIlNExistePasPuisDeposeLeMasque() throws Exception {
        when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);
        stockage.put("t1.png", new byte[]{1, 2, 3});
        verify(client).makeBucket(any(MakeBucketArgs.class));
        ArgumentCaptor<PutObjectArgs> args = ArgumentCaptor.forClass(PutObjectArgs.class);
        verify(client).putObject(args.capture());
        assertThat(args.getValue().bucket()).isEqualTo("masks");
        assertThat(args.getValue().object()).isEqualTo("t1.png");
        assertThat(args.getValue().contentType()).isEqualTo("image/png");
    }

    @Test
    void neRecreePasUnBucketExistant() throws Exception {
        when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        stockage.put("t2.png", new byte[]{9});
        verify(client, never()).makeBucket(any());
    }

    @Test
    void litUnMasqueDansLeBucketParDefautOuUnAutre() throws Exception {
        when(client.getObject(any(GetObjectArgs.class))).thenReturn(reponse(new byte[]{7, 8}), reponse(new byte[]{5}));
        assertThat(stockage.get("t1.png")).containsExactly(7, 8);
        assertThat(stockage.get("reviewed-masks", "t1.png")).containsExactly(5);
        ArgumentCaptor<GetObjectArgs> args = ArgumentCaptor.forClass(GetObjectArgs.class);
        verify(client, org.mockito.Mockito.times(2)).getObject(args.capture());
        assertThat(args.getAllValues()).extracting(GetObjectArgs::bucket).containsExactly("masks", "reviewed-masks");
    }

    @Test
    void urlSigneeValable24h() throws Exception {
        when(client.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class))).thenReturn("http://minio/masks/t1.png?sig");
        assertThat(stockage.presignedUrl("t1.png")).startsWith("http://minio/masks/t1.png");
        ArgumentCaptor<GetPresignedObjectUrlArgs> args = ArgumentCaptor.forClass(GetPresignedObjectUrlArgs.class);
        verify(client).getPresignedObjectUrl(args.capture());
        assertThat(args.getValue().expiry()).isEqualTo(24 * 3600);
    }

    @Test
    void litUneReferenceBucketSlashObjet() throws Exception {
        when(client.getObject(any(GetObjectArgs.class))).thenReturn(reponse(new byte[]{4}), reponse(new byte[]{6}));
        assertThat(stockage.getReference("reviewed-masks/t1.png")).containsExactly(4);
        assertThat(stockage.getReference("http://minio:9000/reviewed-masks/dossier/t1.png")).containsExactly(6);
        ArgumentCaptor<GetObjectArgs> args = ArgumentCaptor.forClass(GetObjectArgs.class);
        verify(client, org.mockito.Mockito.times(2)).getObject(args.capture());
        assertThat(args.getAllValues().get(1).object()).isEqualTo("dossier/t1.png");
    }

    @Test
    void refuseUneReferenceSansBucketOuSansObjet() {
        assertThatThrownBy(() -> stockage.getReference("sans-slash")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stockage.getReference("bucket/")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stockage.getReference("/objet")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seConstruitDepuisLaConfiguration() {
        MockEnvironment env = new MockEnvironment().withProperty("minio.user", "u").withProperty("minio.password", "p")
                .withProperty("minio.url", "http://localhost:9100");
        assertThat(new MaskStorage(env)).isNotNull();
    }
}
