package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record OtaPackageRequest(
        @JsonProperty("package_code") @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9._-]+$")
                String packageCode,
        @JsonProperty("package_type") @NotBlank String packageType,
        @JsonProperty("model_version_id") UUID modelVersionId,
        @NotBlank @Size(max = 32) String version,
        @JsonProperty("artifact_uri") @NotBlank String artifactUri,
        @NotBlank @Pattern(regexp = "(?i)^[0-9a-f]{64}$") String sha256,
        String signature,
        @JsonProperty("size_bytes") @Positive long sizeBytes,
        @JsonProperty("compatible_hardware") @NotNull List<@NotBlank @Size(max = 64) String> compatibleHardware,
        @JsonProperty("min_firmware_version") @Size(max = 32) String minFirmwareVersion,
        @JsonProperty("release_notes") String releaseNotes) {
}
