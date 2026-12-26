package ma.medvision.segmentation.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SegmentationTaskRepository extends JpaRepository<SegmentationTask, UUID> {
    List<SegmentationTask> findByExamIdOrderByCreatedAtDesc(UUID examId);

    interface ModelLatency {
        String getModel();
        Double getAverageMs();
    }

    @Query("""
            select t.model as model, avg(t.latencyMs) as averageMs
            from SegmentationTask t
            where t.status = 'TERMINEE' and t.latencyMs is not null
            group by t.model
            """)
    List<ModelLatency> averageLatencies();

    @Query("select avg(t.diceScore) from SegmentationTask t where t.diceScore is not null")
    Double averageDice();
}
