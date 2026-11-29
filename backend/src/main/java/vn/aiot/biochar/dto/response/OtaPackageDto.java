package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Một dòng trong danh sách gói OTA.
 */
public record OtaPackageDto(
        @JsonProperty("package_id") UUID packageId,
        @JsonProperty("package_code") String packageCode,
        @JsonProperty("package_type") String packageType,
        @JsonProperty("model_version_id") UUID modelVersionId,
        @JsonProperty("model_code") String modelCode,
        @JsonProperty("model_version") String modelVersion,
        @JsonProperty("version") String version,
        @JsonProperty("artifact_uri") String artifactUri,
        @JsonProperty("sha256") String sha256,
        @JsonProperty("signature") String signature,
        @JsonProperty("size_bytes") Long sizeBytes,
        @JsonProperty("min_firmware_version") String minFirmwareVersion,
        @JsonProperty("release_notes") String releaseNotes,
        @JsonProperty("status") String status,
        @JsonProperty("created_by") UUID createdBy,
        @JsonProperty("created_at") OffsetDateTime createdAt,
        @JsonProperty("compatible_hardware") List<String> compatibleHardware) {
}
