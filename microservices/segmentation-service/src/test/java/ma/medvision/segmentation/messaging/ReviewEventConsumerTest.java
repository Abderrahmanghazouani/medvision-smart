package ma.medvision.segmentation.messaging;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import ma.medvision.segmentation.domain.SegmentationTask;
import ma.medvision.segmentation.domain.SegmentationTaskRepository;
import ma.medvision.segmentation.storage.MaskStorage;
import org.junit.jupiter.api.Test;

class ReviewEventConsumerTest {
    @Test void calculatesDiceAndIgnoresDuplicateReviewEvent() throws Exception {
        UUID id=UUID.randomUUID(); var task=new SegmentationTask(id,UUID.randomUUID(),"unet","busi");
        task.complete("ai.png",10,1);
        var tasks=mock(SegmentationTaskRepository.class); var storage=mock(MaskStorage.class);
        when(tasks.findById(id)).thenReturn(Optional.of(task));
        when(storage.get("ai.png")).thenReturn(mask(true));
        when(storage.getReference("https://minio/reviewed-masks/review-v1.png")).thenReturn(mask(true));
        var event=new ReviewEvent(UUID.randomUUID(),UUID.randomUUID(),id,task.getExamId(),"CORRIGER","https://minio/reviewed-masks/review-v1.png");
        var consumer=new ReviewEventConsumer(tasks,storage);
        consumer.onReview(event); consumer.onReview(event);
        assertEquals(1.0,task.getDiceScore());
        verify(tasks,times(1)).save(task);
        verify(storage,times(1)).get("ai.png");
    }

    private static byte[] mask(boolean foreground) throws Exception {
        var image=new BufferedImage(2,1,BufferedImage.TYPE_BYTE_GRAY);
        image.getRaster().setSample(0,0,0,foreground?255:0);
        image.getRaster().setSample(1,0,0,0);
        var output=new ByteArrayOutputStream(); ImageIO.write(image,"png",output); return output.toByteArray();
    }
}
