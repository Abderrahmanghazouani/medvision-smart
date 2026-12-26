package ma.medvision.segmentation.messaging;

import ma.medvision.segmentation.domain.SegmentationTaskRepository;
import ma.medvision.segmentation.storage.MaskStorage;
import ma.medvision.segmentation.service.Dice;
import org.springframework.amqp.rabbit.annotation.*;
import org.springframework.stereotype.Component;

@Component
public class ReviewEventConsumer {
    private final SegmentationTaskRepository tasks; private final MaskStorage storage;
    public ReviewEventConsumer(SegmentationTaskRepository tasks,MaskStorage storage){this.tasks=tasks;this.storage=storage;}
    @RabbitListener(bindings=@QueueBinding(value=@Queue(value="segmentation.masque-valide.q",durable="true",arguments={
            @Argument(name="x-dead-letter-exchange",value="medvision.dlx"),
            @Argument(name="x-dead-letter-routing-key",value="segmentation.masque-valide.dlq")}),
            exchange=@Exchange(value="medvision.events",type="topic",durable="true"),key="masque.valide"))
    public void onReview(ReviewEvent event) throws Exception {
        if(!"VALIDER".equals(event.decision())&& !"CORRIGER".equals(event.decision())) throw new IllegalArgumentException("Unsupported review decision");
        var task=tasks.findById(event.segmentationId()).orElseThrow();
        if(task.getDiceScore()!=null) return;
        if(event.masqueValideUrl()==null) throw new IllegalArgumentException("Missing reviewed mask reference");
        byte[] ai=storage.get(task.getMaskKey()); byte[] human=storage.getReference(event.masqueValideUrl());
        task.dice(Dice.png(ai,human)); tasks.save(task);
    }
}
