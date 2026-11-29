package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Việc OTA tiếp theo mà gateway agent cần thực hiện.
 */
public record OtaAgentTaskDto(
        @JsonProperty("deployment_id") UUID deploymentId,
        @JsonProperty("status") String status,
        @JsonProperty("progress_pct") BigDecimal progressPct,
        @JsonProperty("gateway_id") UUID gatewayId,
        @JsonProperty("gateway_code") String gatewayCode,
        @JsonProperty("hardware_model") String hardwareModel,
        @JsonProperty("firmware_version") String firmwareVersion,
        @JsonProperty("node_id") UUID nodeId,
        @JsonProperty("mcu_model") String mcuModel,
        @JsonProperty("node_firmware_version") String nodeFirmwareVersion,
        @JsonProperty("package_id") UUID packageId,
        @JsonProperty("package_code") String packageCode,
        @JsonProperty("package_type") String packageType,
        @JsonProperty("model_version_id") UUID modelVersionId,
        @JsonProperty("version") String version,
        @JsonProperty("artifact_uri") String artifactUri,
        @JsonProperty("sha256") String sha256,
        @JsonProperty("size_bytes") Long sizeBytes,
        @JsonProperty("min_firmware_version") String minFirmwareVersion,
        @JsonProperty("previous_package_id") UUID previousPackageId,
        @JsonProperty("previous_package_code") String previousPackageCode,
        @JsonProperty("previous_package_type") String previousPackageType,
        @JsonProperty("previous_model_version_id") UUID previousModelVersionId,
        @JsonProperty("previous_version") String previousVersion,
        @JsonProperty("previous_artifact_uri") String previousArtifactUri,
        @JsonProperty("previous_sha256") String previousSha256,
        @JsonProperty("previous_size_bytes") Long previousSizeBytes,
        @JsonProperty("previous_min_firmware_version") String previousMinFirmwareVersion,
        @JsonProperty("compatible_hardware") List<String> compatibleHardware,
        @JsonProperty("previous_compatible_hardware") List<String> previousCompatibleHardware) {
}
