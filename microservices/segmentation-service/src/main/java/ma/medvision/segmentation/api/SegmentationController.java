package ma.medvision.segmentation.api;

import java.util.*;
import ma.medvision.segmentation.domain.SegmentationTask;
import ma.medvision.segmentation.service.SegmentationService;
import ma.medvision.segmentation.domain.SegmentationStats;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/segmentations")
public class SegmentationController {
    private final SegmentationService service;
    public SegmentationController(SegmentationService service){this.service=service;}
    public record CreateRequest(UUID examId,String modele) {}
    public record SegmentationResponse(UUID segmentationId, String statut, Double latenceMs,
            Long surfacePx, String modele, String jeuDonnees, Double diceScore, java.time.Instant dateCreation) {
        static SegmentationResponse from(SegmentationTask task) {
            return new SegmentationResponse(task.getId(), task.getStatus(), task.getLatencyMs(),
                    task.getMaskArea(), task.getModel(), task.publicDataset(), task.getDiceScore(), task.getCreatedAt());
        }
    }

    public record Failure(@com.fasterxml.jackson.annotation.JsonUnwrapped SegmentationResponse task, String error) {}

    @GetMapping("/stats")
    public SegmentationStats stats() {
        return service.stats();
    }
    @PostMapping public ResponseEntity<?> create(@RequestBody CreateRequest request,@RequestHeader(value="X-Correlation-Id",required=false) String requestCorrelationId){
        if(request.examId()==null||request.modele()==null) return ResponseEntity.badRequest().body(Map.of("error","examId et modele requis"));
        String correlationId=requestCorrelationId==null||requestCorrelationId.isBlank()?UUID.randomUUID().toString():requestCorrelationId;
        try { SegmentationTask t=service.run(request.examId(),request.modele(),correlationId); return ResponseEntity.status(201).header("X-Correlation-Id",correlationId).body(SegmentationResponse.from(t)); }
        catch(SegmentationService.SegmentationFailedException e) { return ResponseEntity.status(503).header("X-Correlation-Id",correlationId).body(new Failure(SegmentationResponse.from(e.task()), "Segmentation indisponible")); }
        catch(IllegalArgumentException e) { return ResponseEntity.badRequest().header("X-Correlation-Id",correlationId).body(Map.of("error",e.getMessage())); }
    }
    @GetMapping("/{id}") public SegmentationResponse get(@PathVariable UUID id){return SegmentationResponse.from(service.get(id));}
    @GetMapping(params="examId") public List<SegmentationResponse> byExam(@RequestParam UUID examId){return service.byExam(examId).stream().map(SegmentationResponse::from).toList();}
    @GetMapping("/{id}/mask") public ResponseEntity<byte[]> mask(@PathVariable UUID id) throws Exception {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(service.mask(id));
    }
}
