package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Phiên bản mô hình kèm kết quả nghiệm thu.
 */
public record ModelVersionDto(
        @JsonProperty("model_version_id") UUID modelVersionId,
        @JsonProperty("model_id") UUID modelId,
        @JsonProperty("version") String version,
        @JsonProperty("dataset_version_id") UUID datasetVersionId,
        @JsonProperty("framework") String framework,
        @JsonProperty("quantization") String quantization,
        @JsonProperty("artifact_uri") String artifactUri,
        @JsonProperty("artifact_sha256") String artifactSha256,
        @JsonProperty("size_kb") BigDecimal sizeKb,
        @JsonProperty("target_hardware") String targetHardware,
        @JsonProperty("min_firmware_version") String minFirmwareVersion,
        @JsonProperty("status") String status,
        @JsonProperty("trained_at") OffsetDateTime trainedAt,
        @JsonProperty("approved_by") UUID approvedBy,
        @JsonProperty("approved_at") OffsetDateTime approvedAt,
        @JsonProperty("created_at") OffsetDateTime createdAt,
        @JsonProperty("accuracy") BigDecimal accuracy,
        @JsonProperty("precision") BigDecimal precision,
        @JsonProperty("recall") BigDecimal recall,
        @JsonProperty("f1") BigDecimal f1,
        @JsonProperty("latency_ms_p95") BigDecimal latencyMsP95,
        @JsonProperty("passed") Boolean passed,
        @JsonProperty("input_schema") Object inputSchema,
        @JsonProperty("output_schema") Object outputSchema,
        @JsonProperty("hyperparameters") Object hyperparameters) {
}
