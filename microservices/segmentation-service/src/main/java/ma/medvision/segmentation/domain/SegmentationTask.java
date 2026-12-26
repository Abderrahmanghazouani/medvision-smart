package ma.medvision.segmentation.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="segmentation_task")
public class SegmentationTask {
    @Id private UUID id;
    @Column(nullable=false) private UUID examId;
    @Column(nullable=false) private String model;
    private String dataset;
    @Column(nullable=false) private String status;
    private Double latencyMs;
    private Long maskArea;
    private String maskKey;
    private Double diceScore;
    @Column(length=1000) private String errorMessage;
    @Column(nullable=false) private Instant createdAt;
    @Column(nullable=false) private Instant updatedAt;
    protected SegmentationTask() {}
    public SegmentationTask(UUID id, UUID examId, String model, String dataset) {
        this.id=id; this.examId=examId; this.model=model; this.dataset=dataset; this.status="EN_COURS"; this.createdAt=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS); this.updatedAt=createdAt;
    }
    public String publicDataset() {
        if (dataset == null) return null;
        return "KVASIR_SEG".equalsIgnoreCase(dataset) ? "KVASIR" : dataset.toUpperCase(java.util.Locale.ROOT);
    }
    public void complete(String key,double latency,long area) { status="TERMINEE"; maskKey=key; latencyMs=latency; maskArea=area; updatedAt=Instant.now(); }
    public void dataset(String value) { dataset=value; updatedAt=Instant.now(); }
    public void fail(String error) { status="ECHEC"; errorMessage=error; updatedAt=Instant.now(); }
    public void dice(double value) { diceScore=value; updatedAt=Instant.now(); }
    public UUID getId(){return id;} public UUID getExamId(){return examId;} public String getModel(){return model;} public String getDataset(){return dataset;} public String getStatus(){return status;} public Double getLatencyMs(){return latencyMs;} public Long getMaskArea(){return maskArea;} public String getMaskKey(){return maskKey;} public Double getDiceScore(){return diceScore;} public String getErrorMessage(){return errorMessage;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
