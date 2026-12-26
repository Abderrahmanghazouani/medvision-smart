package ma.medvision.segmentation.domain;

import java.util.Map;

public record SegmentationStats(long nb, Map<String, Double> latenceMoyenneParModeleMs,
                                Double diceIaHumainMoyen) {}
