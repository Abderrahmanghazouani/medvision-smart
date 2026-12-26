package ma.medvision.segmentation.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SegmentationTaskRepository extends JpaRepository<SegmentationTask, UUID> {
    List<SegmentationTask> findByExamIdOrderByCreatedAtDesc(UUID examId);
}
