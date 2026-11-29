package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record ModelMetricRequest(
        @JsonProperty("dataset_version_id") UUID datasetVersionId,
        @NotBlank String split,
        @NotBlank String environment,
        @JsonProperty("metric_name") @NotBlank String metricName,
        @JsonProperty("metric_value") @NotNull BigDecimal metricValue,
        @JsonProperty("per_class") Map<String, Object> perClass) {
}
