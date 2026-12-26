package ma.medvision.segmentation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.UUID;
import ma.medvision.segmentation.client.*;
import ma.medvision.segmentation.domain.*;
import ma.medvision.segmentation.messaging.SegmentationEvents;
import ma.medvision.segmentation.storage.MaskStorage;
import org.junit.jupiter.api.Test;

class SegmentationServiceTest {
    @Test void successStoresMaskMarksTaskAndPublishesEvent() throws Exception {
        var repo=mock(SegmentationTaskRepository.class); var exams=mock(ExamImageClient.class); var infer=mock(InferenceClient.class); var storage=mock(MaskStorage.class); var events=mock(SegmentationEvents.class);
        when(exams.fetch(anyString())).thenReturn(new ImageData("busi","image/png",new byte[]{1}));
        when(infer.predict(anyString(),anyString(),anyString(),any(),any())).thenReturn(new InferenceClient.Prediction("AQ==",12.5,4,64,48));
        when(storage.presignedUrl(anyString())).thenReturn("https://minio/masks/test.png?signature=test");
        var service=new SegmentationService(repo,exams,infer,storage,events); var result=service.run(UUID.randomUUID(),"unet");
        assertEquals("TERMINEE",result.getStatus()); verify(storage).put(eq(result.getId()+".png"),any());
        var event=org.mockito.ArgumentCaptor.forClass(java.util.Map.class); verify(events).completed(event.capture());
        assertEquals("segmentation.terminee",event.getValue().get("type"));
        assertEquals("BUSI",event.getValue().get("jeuDonnees"));
        assertEquals("UNET",event.getValue().get("modele"));
        assertEquals(64,event.getValue().get("largeur"));
        assertEquals("https://minio/masks/test.png?signature=test",event.getValue().get("maskUrl"));
    }
    @Test void inferenceFailurePersistsFailedStatus() {
        var repo=mock(SegmentationTaskRepository.class); var exams=mock(ExamImageClient.class); var infer=mock(InferenceClient.class); var storage=mock(MaskStorage.class); var events=mock(SegmentationEvents.class);
        when(exams.fetch(anyString())).thenReturn(new ImageData("busi","image/png",new byte[]{1})); when(infer.predict(anyString(),anyString(),anyString(),any(),any())).thenThrow(new RuntimeException("offline"));
        var service=new SegmentationService(repo,exams,infer,storage,events); assertThrows(SegmentationService.SegmentationFailedException.class,()->service.run(UUID.randomUUID(),"unet"));
        verify(repo,times(3)).save(any(SegmentationTask.class)); verifyNoInteractions(events);
    }
    @Test void examImageFailurePersistsFailedTask() {
        UUID examId=UUID.randomUUID(); var repo=mock(SegmentationTaskRepository.class); var exams=mock(ExamImageClient.class);
        var infer=mock(InferenceClient.class); var storage=mock(MaskStorage.class); var events=mock(SegmentationEvents.class);
        when(exams.fetch(examId.toString())).thenThrow(new RuntimeException("gRPC offline"));
        var service=new SegmentationService(repo,exams,infer,storage,events);
        assertThrows(SegmentationService.SegmentationFailedException.class,()->service.run(examId,"unet"));
        var captor=org.mockito.ArgumentCaptor.forClass(SegmentationTask.class);
        verify(repo,times(2)).save(captor.capture());
        assertEquals("ECHEC",captor.getValue().getStatus());
        assertNull(captor.getValue().getDataset());
    }
}
