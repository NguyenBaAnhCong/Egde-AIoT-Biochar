package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record InferenceRequest(
        @JsonProperty("model_version_id") @NotNull UUID modelVersionId,
        @JsonProperty("gateway_code") @NotBlank @Size(max = 32) String gatewayCode,
        @JsonProperty("node_id") UUID nodeId,
        @JsonProperty("plot_id") UUID plotId,
        @JsonProperty("inferred_at") @NotNull OffsetDateTime inferredAt,
        @JsonProperty("task_type") @NotBlank String taskType,
        @JsonProperty("input_record_id") UUID inputRecordId,
        @JsonProperty("input_reading_id") @PositiveOrZero Long inputReadingId,
        @JsonProperty("input_features") Map<String, Object> inputFeatures,
        @NotNull Map<String, Object> prediction,
        @JsonProperty("predicted_label") @Size(max = 32) String predictedLabel,
        @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal confidence,
        @JsonProperty("anomaly_score") BigDecimal anomalyScore,
        @JsonProperty("is_anomaly") Boolean isAnomaly,
        @JsonProperty("latency_ms") @DecimalMin("0.0") BigDecimal latencyMs,
        @JsonProperty("ground_truth_label") @Size(max = 32) String groundTruthLabel) {
}
