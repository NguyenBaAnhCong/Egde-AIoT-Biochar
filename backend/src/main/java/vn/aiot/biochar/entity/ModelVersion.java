package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ModelVersion(
        UUID modelVersionId,
        UUID modelId,
        String modelCode,
        String taskType,
        String version,
        UUID datasetVersionId,
        String framework,
        String quantization,
        String artifactUri,
        String artifactSha256,
        BigDecimal sizeKb,
        Object inputSchema,
        Object outputSchema,
        Object hyperparameters,
        String targetHardware,
        String minFirmwareVersion,
        String status,
        OffsetDateTime trainedAt,
        UUID approvedBy,
        OffsetDateTime approvedAt,
        OffsetDateTime createdAt,
        BigDecimal accuracy,
        BigDecimal precision,
        BigDecimal recall,
        BigDecimal f1,
        BigDecimal latencyMsP95,
        Boolean passed) {
}
