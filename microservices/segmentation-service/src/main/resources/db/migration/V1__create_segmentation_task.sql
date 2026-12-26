CREATE TABLE segmentation_task (
 id UUID PRIMARY KEY,
 exam_id UUID NOT NULL,
 model VARCHAR(32) NOT NULL,
 dataset VARCHAR(32) NOT NULL,
 status VARCHAR(16) NOT NULL CHECK (status IN ('EN_COURS','TERMINEE','ECHEC')),
 latency_ms DOUBLE PRECISION,
 mask_area BIGINT,
 mask_key VARCHAR(512),
 dice_score DOUBLE PRECISION CHECK (dice_score IS NULL OR (dice_score >= 0 AND dice_score <= 1)),
 error_message VARCHAR(1000),
 created_at TIMESTAMPTZ NOT NULL,
 updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_segmentation_exam_created ON segmentation_task(exam_id, created_at DESC);
