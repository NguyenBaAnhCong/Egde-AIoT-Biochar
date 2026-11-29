package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một kết quả suy luận do gateway gửi lên.
 */
public record InferenceResultDto(
        @JsonProperty("inference_id") UUID inferenceId,
        @JsonProperty("model_version_id") UUID modelVersionId,
        @JsonProperty("model_code") String modelCode,
        @JsonProperty("model_version") String modelVersion,
        @JsonProperty("gateway_id") UUID gatewayId,
        @JsonProperty("gateway_code") String gatewayCode,
        @JsonProperty("node_id") UUID nodeId,
        @JsonProperty("plot_id") UUID plotId,
        @JsonProperty("inferred_at") OffsetDateTime inferredAt,
        @JsonProperty("task_type") String taskType,
        @JsonProperty("input_record_id") UUID inputRecordId,
        @JsonProperty("input_reading_id") Long inputReadingId,
        @JsonProperty("predicted_label") String predictedLabel,
        @JsonProperty("confidence") BigDecimal confidence,
        @JsonProperty("anomaly_score") BigDecimal anomalyScore,
        @JsonProperty("is_anomaly") Boolean isAnomaly,
        @JsonProperty("latency_ms") BigDecimal latencyMs,
        @JsonProperty("ground_truth_label") String groundTruthLabel,
        @JsonProperty("received_at") OffsetDateTime receivedAt,
        @JsonProperty("input_features") Object inputFeatures,
        @JsonProperty("prediction") Object prediction) {
}
