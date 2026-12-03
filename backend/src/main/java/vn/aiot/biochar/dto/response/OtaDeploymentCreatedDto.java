package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/**
 * Kết quả tạo đợt triển khai OTA.
 */
public record OtaDeploymentCreatedDto(
        @JsonProperty("deployment_id") UUID deploymentId) {
}
