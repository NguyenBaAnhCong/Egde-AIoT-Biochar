package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record InferenceResult(
        UUID inferenceId,
        UUID modelVersionId,
        String modelCode,
        String modelVersion,
        UUID gatewayId,
        String gatewayCode,
        UUID nodeId,
        UUID plotId,
        OffsetDateTime inferredAt,
        String taskType,
        UUID inputRecordId,
        Long inputReadingId,
        Object inputFeatures,
        Object prediction,
        String predictedLabel,
        BigDecimal confidence,
        BigDecimal anomalyScore,
        Boolean isAnomaly,
        BigDecimal latencyMs,
        String groundTruthLabel,
        OffsetDateTime receivedAt) {
}
