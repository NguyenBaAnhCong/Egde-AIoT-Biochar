package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Kết quả so sánh phiên bản mô hình với tiêu chí nghiệm thu.
 */
public record ModelAcceptanceDto(
        @JsonProperty("model_code") String modelCode,
        @JsonProperty("task_type") String taskType,
        @JsonProperty("version") String version,
        @JsonProperty("status") String status,
        @JsonProperty("model_version_id") UUID modelVersionId,
        @JsonProperty("accuracy") BigDecimal accuracy,
        @JsonProperty("precision") BigDecimal precision,
        @JsonProperty("recall") BigDecimal recall,
        @JsonProperty("f1") BigDecimal f1,
        @JsonProperty("n_inferences") Long nInferences,
        @JsonProperty("latency_ms_avg") BigDecimal latencyMsAvg,
        @JsonProperty("latency_ms_p95") BigDecimal latencyMsP95,
        @JsonProperty("accuracy_ok") Boolean accuracyOk,
        @JsonProperty("precision_ok") Boolean precisionOk,
        @JsonProperty("recall_ok") Boolean recallOk,
        @JsonProperty("f1_ok") Boolean f1Ok,
        @JsonProperty("latency_ok") Boolean latencyOk,
        @JsonProperty("passed") Boolean passed) {
}
