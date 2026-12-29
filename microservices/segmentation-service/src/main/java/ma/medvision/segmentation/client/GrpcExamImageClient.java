package ma.medvision.segmentation.client;

import io.grpc.StatusRuntimeException;
import net.devh.boot.grpc.client.inject.GrpcClient;
import ma.medvision.proto.image.v1.GetImageRequest;
import ma.medvision.proto.image.v1.ImageServiceGrpc;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!fake-exam-image")
public class GrpcExamImageClient implements ExamImageClient {
    @GrpcClient("exam-image") private ImageServiceGrpc.ImageServiceBlockingStub stub;
    // Delai maximal de l'appel gRPC GetImage. 3 s etaient trop courts au premier appel (demarrage a froid) : 503.
    @Value("${EXAM_GRPC_TIMEOUT_SECONDS:10}") private long timeoutSeconds = 10;
    @Override public ImageData fetch(String examId) {
        var response=stub.withDeadlineAfter(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
                .getImage(GetImageRequest.newBuilder().setExamId(examId).build());
        if (response.getImage().isEmpty()) throw new IllegalStateException("Empty image from exam-image-service");
        String rawDataset=response.getJeuDonnees().toUpperCase(java.util.Locale.ROOT);
        String dataset=rawDataset.startsWith("KVASIR")?"kvasir":rawDataset.equals("BUSI")?"busi":null;
        if(dataset==null) throw new IllegalArgumentException("Unsupported dataset from exam-image-service");
        return new ImageData(dataset, response.getContentType(), response.getImage().toByteArray());
    }
}
