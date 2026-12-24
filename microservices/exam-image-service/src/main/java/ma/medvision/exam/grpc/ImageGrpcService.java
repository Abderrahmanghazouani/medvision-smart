package ma.medvision.exam.grpc;

import com.google.protobuf.ByteString;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import ma.medvision.exam.entity.Examen;
import ma.medvision.exam.entity.Image;
import ma.medvision.exam.entity.JeuDonnees;
import ma.medvision.exam.exception.ExamenIntrouvableException;
import ma.medvision.exam.service.ExamenService;
import ma.medvision.exam.storage.ObjetIntrouvableException;
import ma.medvision.exam.storage.StockageIndisponibleException;
import ma.medvision.proto.image.v1.GetImageRequest;
import ma.medvision.proto.image.v1.GetImageResponse;
import ma.medvision.proto.image.v1.ImageServiceGrpc;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.UUID;

/**
 * Serveur gRPC (chapitre « Contrat gRPC ») : segmentation-service appelle GetImage pour récupérer
 * l'image d'un examen en octets. On hérite de la classe générée à partir d'image.proto.
 */
@GrpcService
public class ImageGrpcService extends ImageServiceGrpc.ImageServiceImplBase {

    private final ExamenService examens;

    public ImageGrpcService(ExamenService examens) {
        this.examens = examens;
    }

    @Override
    public void getImage(GetImageRequest requete, StreamObserver<GetImageResponse> reponse) {
        UUID id;
        try {
            id = UUID.fromString(requete.getExamId());
        } catch (IllegalArgumentException e) {
            reponse.onError(Status.INVALID_ARGUMENT
                    .withDescription("exam_id n'est pas un UUID : " + requete.getExamId()).asRuntimeException());
            return;
        }
        try {
            ExamenService.ImageLue lue = examens.lireImage(id);
            Examen examen = lue.examen();
            Image image = examen.getImage();
            reponse.onNext(GetImageResponse.newBuilder()
                    .setExamId(examen.getId().toString())
                    .setJeuDonnees(versProto(examen.getJeuDonnees()))
                    .setContentType(lue.typeMime())
                    .setImage(ByteString.copyFrom(lue.contenu()))
                    .setLargeur(image.getLargeur())
                    .setHauteur(image.getHauteur())
                    .build());
            reponse.onCompleted();
        } catch (ExamenIntrouvableException | ObjetIntrouvableException e) {
            reponse.onError(Status.NOT_FOUND.withDescription(e.getMessage()).asRuntimeException());
        } catch (StockageIndisponibleException e) {
            // Le client (Resilience4j) refera une tentative, puis passera la tâche en ECHEC
            reponse.onError(Status.UNAVAILABLE.withDescription(e.getMessage()).asRuntimeException());
        }
    }

    /** Le contrat gRPC écrit « KVASIR_SEG » ; notre base écrit « KVASIR » (diagramme de classes). */
    static String versProto(JeuDonnees jeu) {
        return switch (jeu) {
            case BUSI -> "BUSI";
            case KVASIR -> "KVASIR_SEG";
        };
    }
}
