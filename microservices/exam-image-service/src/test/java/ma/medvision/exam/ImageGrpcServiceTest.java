package ma.medvision.exam;

import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import ma.medvision.exam.dto.ExamenCreationDTO;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.entity.Modalite;
import ma.medvision.exam.service.ExamenService;
import ma.medvision.proto.image.v1.GetImageRequest;
import ma.medvision.proto.image.v1.GetImageResponse;
import ma.medvision.proto.image.v1.ImageServiceGrpc;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * On joue le rôle de segmentation-service : un client gRPC appelle GetImage.
 * Le canal « en mémoire » (in-process) évite d'ouvrir un vrai port réseau.
 */
@SpringBootTest(properties = "grpc.server.in-process-name=" + ImageGrpcServiceTest.SERVEUR)
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class ImageGrpcServiceTest {

    static final String SERVEUR = "exam-image-grpc-test";

    @Autowired ExamenService examens;

    private ManagedChannel canal;
    private ImageServiceGrpc.ImageServiceBlockingStub client;

    @BeforeEach
    void ouvrirCanal() {
        canal = InProcessChannelBuilder.forName(SERVEUR).directExecutor().build();
        client = ImageServiceGrpc.newBlockingStub(canal);
    }

    @AfterEach
    void fermerCanal() {
        canal.shutdownNow();
    }

    private Examen examen(JeuDonnees jeu, Modalite modalite, byte[] image) {
        return examens.creer(new ExamenCreationDTO(jeu, modalite, null, null, Map.of()), image, "img.png", UUID.randomUUID());
    }

    @Test
    void renvoieLImageEtSesInformations() {
        byte[] png = Images.png(64, 48);
        Examen ex = examen(JeuDonnees.BUSI, Modalite.ECHOGRAPHIE, png);

        GetImageResponse reponse = client.getImage(GetImageRequest.newBuilder().setExamId(ex.getId().toString()).build());

        assertThat(reponse.getExamId()).isEqualTo(ex.getId().toString());
        assertThat(reponse.getJeuDonnees()).isEqualTo("BUSI");
        assertThat(reponse.getContentType()).isEqualTo("image/png");
        assertThat(reponse.getLargeur()).isEqualTo(64);
        assertThat(reponse.getHauteur()).isEqualTo(48);
        assertThat(reponse.getImage().toByteArray()).isEqualTo(png);
    }

    @Test
    void ecritKvasirSegCommeDansLeContrat() {
        Examen ex = examen(JeuDonnees.KVASIR, Modalite.COLOSCOPIE, Images.jpeg(16, 16));

        GetImageResponse reponse = client.getImage(GetImageRequest.newBuilder().setExamId(ex.getId().toString()).build());

        assertThat(reponse.getJeuDonnees()).isEqualTo("KVASIR_SEG");
        assertThat(reponse.getContentType()).isEqualTo("image/jpeg");
    }

    @Test
    void identifiantQuiNestPasUnUuidDonneInvalidArgument() {
        assertThatThrownBy(() -> client.getImage(GetImageRequest.newBuilder().setExamId("abc").build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void examenInconnuDonneNotFound() {
        assertThatThrownBy(() -> client.getImage(GetImageRequest.newBuilder().setExamId(UUID.randomUUID().toString()).build()))
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.NOT_FOUND);
    }
}
