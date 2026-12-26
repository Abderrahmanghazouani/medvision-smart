package ma.medvision.segmentation.api;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import ma.medvision.segmentation.domain.*;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import com.fasterxml.jackson.databind.SerializationFeature;
import ma.medvision.segmentation.service.SegmentationService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SegmentationControllerTest {
    @Test void returnsDetailsOnCreateReadAndHistory() throws Exception {
        var service = mock(SegmentationService.class);
        var task = new SegmentationTask(UUID.randomUUID(), UUID.randomUUID(), "unet", "kvasir");
        // PostgreSQL timestamptz stores microseconds. Creation and retrieval must agree.
        org.junit.jupiter.api.Assertions.assertEquals(0, task.getCreatedAt().getNano() % 1000);
        task.complete("test.png", 12.5, 42);
        when(service.run(eq(task.getExamId()), eq("unet"), any())).thenReturn(task);
        when(service.get(task.getId())).thenReturn(task);
        when(service.byExam(task.getExamId())).thenReturn(List.of(task));
        var json = new MappingJackson2HttpMessageConverter();
        json.getObjectMapper().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var mvc = MockMvcBuilders.standaloneSetup(new SegmentationController(service))
                .setMessageConverters(json).build();
        String base = "/api/v1/segmentations";
        mvc.perform(post(base).contentType("application/json")
                .content(json.getObjectMapper().writeValueAsBytes(Map.of("examId", task.getExamId(), "modele", "unet"))))
                .andExpect(status().isCreated()).andExpectAll(details("$", task))
                .andExpect(jsonPath("$.diceScore").value(org.hamcrest.Matchers.nullValue()));
        task.dice(0.85);
        mvc.perform(get(base + "/" + task.getId())).andExpectAll(details("$", task))
                .andExpect(jsonPath("$.diceScore").value(0.85));
        mvc.perform(get(base).param("examId", task.getExamId().toString())).andExpectAll(details("$[0]", task))
                .andExpect(jsonPath("$[0].diceScore").value(0.85));
    }

    private ResultMatcher[] details(String path, SegmentationTask task) {
        return new ResultMatcher[] {
            jsonPath(path + ".modele").value("unet"),
            jsonPath(path + ".jeuDonnees").value("KVASIR"),
            jsonPath(path + ".dateCreation").value(task.getCreatedAt().toString()),
            jsonPath(path + ".surfacePx").value(42),
            jsonPath(path + ".latenceMs").value(12.5)
        };
    }

    @Test void statsRouteHandlesEmptyDatabaseAndMeasurements() throws Exception {
        var repo = mock(SegmentationTaskRepository.class);
        var service = new SegmentationService(repo, null, null, null, null);
        var mvc = MockMvcBuilders.standaloneSetup(new SegmentationController(service)).build();
        String path = "/api/v1/segmentations/stats";
        when(repo.averageDice()).thenReturn(null);
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.nb").value(0))
                .andExpect(jsonPath("$.latenceMoyenneParModeleMs").isEmpty())
                .andExpect(jsonPath("$.diceIaHumainMoyen").value(org.hamcrest.Matchers.nullValue()));
        var row = mock(SegmentationTaskRepository.ModelLatency.class);
        when(row.getModel()).thenReturn("unet");
        when(row.getAverageMs()).thenReturn(21.5);
        when(repo.averageLatencies()).thenReturn(List.of(row));
        when(repo.count()).thenReturn(3L);
        when(repo.averageDice()).thenReturn(0.7);
        mvc.perform(get(path)).andExpect(jsonPath("$.nb").value(3))
                .andExpect(jsonPath("$.latenceMoyenneParModeleMs.unet").value(21.5))
                .andExpect(jsonPath("$.diceIaHumainMoyen").value(0.7));
    }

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
        var task = new SegmentationTask(UUID.randomUUID(), UUID.randomUUID(), "unet", null);
        task.fail("offline");
        var service=mock(SegmentationService.class);
        when(service.run(any(),anyString(),any())).thenThrow(new SegmentationService.SegmentationFailedException(task,new RuntimeException("offline")));
        var mvc=MockMvcBuilders.standaloneSetup(new SegmentationController(service)).build();
        mvc.perform(post("/api/v1/segmentations").header("X-Correlation-Id","corr-test").contentType("application/json")
                .content("{\"examId\":\"11111111-1111-1111-1111-111111111111\",\"modele\":\"unet\"}"))
          .andExpect(status().isServiceUnavailable()).andExpect(header().string("X-Correlation-Id","corr-test"))
          .andExpect(jsonPath("$.modele").value("unet"))
          .andExpect(jsonPath("$.error").value("Segmentation indisponible"))
          .andExpect(jsonPath("$.segmentationId").value(task.getId().toString()))
          .andExpect(jsonPath("$.statut").value("ECHEC"));
    }
}
