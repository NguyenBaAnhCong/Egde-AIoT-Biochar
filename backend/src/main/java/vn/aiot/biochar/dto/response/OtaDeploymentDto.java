package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một dòng trong danh sách đợt triển khai OTA.
 */
public record OtaDeploymentDto(
        @JsonProperty("deployment_id") UUID deploymentId,
        @JsonProperty("package_id") UUID packageId,
        @JsonProperty("package_code") String packageCode,
        @JsonProperty("package_type") String packageType,
        @JsonProperty("package_version") String packageVersion,
        @JsonProperty("artifact_uri") String artifactUri,
        @JsonProperty("sha256") String sha256,
        @JsonProperty("size_bytes") Long sizeBytes,
        @JsonProperty("model_version_id") UUID modelVersionId,
        @JsonProperty("gateway_id") UUID gatewayId,
        @JsonProperty("gateway_code") String gatewayCode,
        @JsonProperty("hardware_model") String hardwareModel,
        @JsonProperty("node_id") UUID nodeId,
        @JsonProperty("node_code") String nodeCode,
        @JsonProperty("previous_package_id") UUID previousPackageId,
        @JsonProperty("attempt_no") Integer attemptNo,
        @JsonProperty("status") String status,
        @JsonProperty("progress_pct") BigDecimal progressPct,
        @JsonProperty("integrity_ok") Boolean integrityOk,
        @JsonProperty("compatibility_ok") Boolean compatibilityOk,
        @JsonProperty("started_at") OffsetDateTime startedAt,
        @JsonProperty("finished_at") OffsetDateTime finishedAt,
        @JsonProperty("duration_s") BigDecimal durationS,
        @JsonProperty("error_message") String errorMessage,
        @JsonProperty("initiated_by") UUID initiatedBy,
        @JsonProperty("created_at") OffsetDateTime createdAt) {
}
