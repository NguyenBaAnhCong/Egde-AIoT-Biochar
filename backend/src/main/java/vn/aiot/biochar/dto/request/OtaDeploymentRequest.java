package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record OtaDeploymentRequest(
        @JsonProperty("package_id") @NotNull UUID packageId,
        @JsonProperty("gateway_code") @NotBlank @Size(max = 32) String gatewayCode,
        @JsonProperty("node_id") UUID nodeId) {
}
