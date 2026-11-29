package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record ModelVersionRequest(
        @NotBlank @Size(max = 32) String version,
        @JsonProperty("dataset_version_id") UUID datasetVersionId,
        @NotBlank String framework,
        String quantization,
        @JsonProperty("artifact_uri") @NotBlank String artifactUri,
        @JsonProperty("artifact_sha256") @NotBlank @Pattern(regexp = "(?i)^[0-9a-f]{64}$") String artifactSha256,
        @JsonProperty("size_kb") @Positive BigDecimal sizeKb,
        @JsonProperty("input_schema") Map<String, Object> inputSchema,
        @JsonProperty("output_schema") Map<String, Object> outputSchema,
        Map<String, Object> hyperparameters,
        @JsonProperty("target_hardware") @Size(max = 64) String targetHardware,
        @JsonProperty("min_firmware_version") @Size(max = 32) String minFirmwareVersion) {
}
