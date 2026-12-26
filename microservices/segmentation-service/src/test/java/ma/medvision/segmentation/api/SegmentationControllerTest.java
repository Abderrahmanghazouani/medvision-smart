package ma.medvision.segmentation.api;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.UUID;
import ma.medvision.segmentation.service.SegmentationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SegmentationControllerTest {
    @Test void rejectsMissingRequestFields() throws Exception {
        var service=mock(SegmentationService.class); var mvc=MockMvcBuilders.standaloneSetup(new SegmentationController(service)).build();
        mvc.perform(post("/api/v1/segmentations").contentType("application/json").content("{}"))
          .andExpect(status().isBadRequest()); verifyNoInteractions(service);
    }
    @Test void unknownTaskReturnsNotFound() throws Exception {
        var service=mock(SegmentationService.class); when(service.get(any())).thenThrow(new java.util.NoSuchElementException());
        var mvc=MockMvcBuilders.standaloneSetup(new SegmentationController(service)).setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/api/v1/segmentations/"+UUID.randomUUID())).andExpect(status().isNotFound());
    }
    @Test void failureReturns503AndKeepsCorrelationId() throws Exception {
        var taskId=UUID.randomUUID(); var service=mock(SegmentationService.class);
        when(service.run(any(),anyString(),any())).thenThrow(new SegmentationService.SegmentationFailedException(taskId,new RuntimeException("offline")));
        var mvc=MockMvcBuilders.standaloneSetup(new SegmentationController(service)).build();
        mvc.perform(post("/api/v1/segmentations").header("X-Correlation-Id","corr-test").contentType("application/json")
                .content("{\"examId\":\"11111111-1111-1111-1111-111111111111\",\"modele\":\"unet\"}"))
          .andExpect(status().isServiceUnavailable()).andExpect(header().string("X-Correlation-Id","corr-test"))
          .andExpect(jsonPath("$.statut").value("ECHEC"));
    }
}
