package ma.medvision.segmentation.service;

import java.util.*;
import java.util.concurrent.Callable;
import java.util.Base64;
import ma.medvision.segmentation.client.*;
import ma.medvision.segmentation.domain.*;
import ma.medvision.segmentation.messaging.SegmentationEvents;
import ma.medvision.segmentation.storage.MaskStorage;
import org.springframework.stereotype.Service;

@Service
public class SegmentationService {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(SegmentationService.class);
    private final SegmentationTaskRepository tasks; private final ExamImageClient exams; private final InferenceClient inference;
    private final MaskStorage storage; private final SegmentationEvents events;
    public SegmentationService(SegmentationTaskRepository t,ExamImageClient e,InferenceClient i,MaskStorage s,SegmentationEvents q){tasks=t;exams=e;inference=i;storage=s;events=q;}
    public SegmentationTask run(UUID examId,String model) { return run(examId,model,null); }
    public SegmentationTask run(UUID examId,String model,String correlationId) {
        if(correlationId==null||correlationId.isBlank()) correlationId=UUID.randomUUID().toString();
        final String cid=correlationId;
        model=model.toLowerCase(Locale.ROOT);
        if(!List.of("unet","unetpp","segformer").contains(model)) throw new IllegalArgumentException("Unsupported model");
        var task=new SegmentationTask(UUID.randomUUID(),examId,model,null); tasks.save(task);
        try {
            var image=exams.fetch(examId.toString()); task.dataset(image.dataset()); tasks.save(task);
            var prediction=inference.predict(model,image.dataset(),image.contentType(),image.bytes(),cid);
            byte[] png=Base64.getDecoder().decode(prediction.maskBase64()); String key=task.getId()+".png";
            storage.put(key,png); task.complete(key,prediction.latencyMs(),prediction.area()); tasks.save(task);
            var event=new java.util.LinkedHashMap<String,Object>(); event.put("eventId",UUID.randomUUID()); event.put("type","segmentation.terminee");
            event.put("occurredAt",java.time.Instant.now()); event.put("correlationId",cid); event.put("segmentationId",task.getId());
            event.put("examId",examId); event.put("modele",model.toUpperCase(Locale.ROOT));
            event.put("jeuDonnees",task.publicDataset()); event.put("maskUrl",storage.presignedUrl(key));
            event.put("largeur",prediction.width()); event.put("hauteur",prediction.height());
            event.put("latenceMs",prediction.latencyMs()); event.put("surfacePx",prediction.area());
            events.completed(event);
        } catch(Exception failure) {
            task.fail(failure.getClass().getSimpleName()+": "+failure.getMessage()); tasks.save(task);
            log.error("Segmentation failed taskId={} correlationId={} reasonType={}",task.getId(),cid,failure.getClass().getSimpleName());
            throw new SegmentationFailedException(task,failure);
        }
        return task;
    }
    @org.springframework.transaction.annotation.Transactional(readOnly = true,
            isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public SegmentationStats stats() {
        Map<String, Double> latencies = new TreeMap<>();
        for (var row : tasks.averageLatencies()) {
            latencies.put(row.getModel(), row.getAverageMs());
        }
        return new SegmentationStats(tasks.count(), latencies, tasks.averageDice());
    }

    public byte[] mask(UUID id) throws Exception { var task=tasks.findById(id).orElseThrow(); if(!"TERMINEE".equals(task.getStatus())||task.getMaskKey()==null) throw new NoSuchElementException("Mask unavailable"); return storage.get(task.getMaskKey()); }
    public List<SegmentationTask> byExam(UUID id){return tasks.findByExamIdOrderByCreatedAtDesc(id);}
    public SegmentationTask get(UUID id){return tasks.findById(id).orElseThrow();}
    public static class SegmentationFailedException extends RuntimeException {
        private final SegmentationTask task;

        public SegmentationFailedException(SegmentationTask task, Throwable cause) {
            super("Segmentation failed", cause);
            this.task = task;
        }

        public SegmentationTask task() { return task; }
    }
}
