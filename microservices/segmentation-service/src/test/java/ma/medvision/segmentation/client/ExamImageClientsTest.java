package ma.medvision.segmentation.client;

import com.google.protobuf.ByteString;
import ma.medvision.proto.image.v1.GetImageRequest;
import ma.medvision.proto.image.v1.GetImageResponse;
import ma.medvision.proto.image.v1.ImageServiceGrpc;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lecture de l'image d'un examen : client gRPC (stub simulé) et faux client du profil de test. */
class ExamImageClientsTest {

    private final ImageServiceGrpc.ImageServiceBlockingStub stub = mock(ImageServiceGrpc.ImageServiceBlockingStub.class);

    private GrpcExamImageClient client(String jeu, byte[] image) {
        when(stub.withDeadlineAfter(anyLong(), any(TimeUnit.class))).thenReturn(stub);
        when(stub.getImage(any(GetImageRequest.class))).thenReturn(GetImageResponse.newBuilder()
                .setExamId("e1").setJeuDonnees(jeu).setContentType("image/png").setImage(ByteString.copyFrom(image)).build());
        GrpcExamImageClient c = new GrpcExamImageClient();
        ReflectionTestUtils.setField(c, "stub", stub);
        return c;
    }

    @Test
    void busiEtKvasirSontTraduitsEnNomDeModele() {
        assertThat(client("BUSI", new byte[]{1}).fetch("e1").dataset()).isEqualTo("busi");
        assertThat(client("KVASIR_SEG", new byte[]{1}).fetch("e1").dataset()).isEqualTo("kvasir");
        ImageData d = client("kvasir", new byte[]{1, 2}).fetch("e1");
        assertThat(d.contentType()).isEqualTo("image/png");
        assertThat(d.bytes()).containsExactly(1, 2);
        verify(stub, org.mockito.Mockito.atLeastOnce()).withDeadlineAfter(eq(10L), eq(TimeUnit.SECONDS));
    }

    @Test
    void imageVideOuJeuInconnuSontRefuses() {
        assertThatThrownBy(() -> client("BUSI", new byte[0]).fetch("e1")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> client("CHEST_XRAY", new byte[]{1}).fetch("e1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fauxClientProduitUnPngBusi() {
        ImageData d = new FakeExamImageClient().fetch("x");
        assertThat(d.dataset()).isEqualTo("busi");
        assertThat(d.bytes()).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
    }

    @Test
    void imageDataCompareLeContenuDuTableau() {
        ImageData a = new ImageData("busi", "image/png", new byte[]{1, 2});
        ImageData b = new ImageData("busi", "image/png", new byte[]{1, 2});
        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b).isNotEqualTo(new ImageData("busi", "image/png", new byte[]{3}));
        assertThat(a).isNotEqualTo("autre chose");
        assertThat(a.toString()).contains("2 octets");
        assertThat(new ImageData("busi", null, null).toString()).contains("0 octets");
    }
}
