package vn.aiot.biochar.modules.tv6;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dao.Tv6OtaDao.DeploymentUpdate;
import vn.aiot.biochar.dao.Tv6OtaDao.PackageInput;

@RestController
@RequestMapping("/api/v1/ota")
public class Tv6OtaController {

    private final Tv6OtaService service;

    public Tv6OtaController(Tv6OtaService service) {
        this.service = service;
    }

    @GetMapping("/packages")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<List<Map<String, Object>>> packages() {
        return ApiResponse.of(service.packages());
    }

    @GetMapping("/kpis")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<List<Map<String, Object>>> kpis() {
        return ApiResponse.of(service.kpis());
    }

    @GetMapping("/packages/{packageId}")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<Map<String, Object>> packageDetails(@PathVariable UUID packageId) {
        return ApiResponse.of(service.packageDetails(packageId));
    }

    @PostMapping("/packages")
    @PreAuthorize("hasAuthority('ota.write')")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> createPackage(
            @Valid @RequestBody PackageRequest request) {
        UUID packageId = service.createPackage(request.toInput(), Tv6Actor.userId());
        return ResponseEntity.created(URI.create("/api/v1/ota/packages/" + packageId))
                .body(ApiResponse.of(Map.of("package_id", packageId)));
    }

    @PostMapping("/packages/{packageId}/release")
    @PreAuthorize("hasAuthority('ota.write')")
    public ApiResponse<Map<String, String>> releasePackage(@PathVariable UUID packageId) {
        service.releasePackage(packageId, Tv6Actor.userId());
        return ApiResponse.of(Map.of("status", "RELEASED"));
    }

    @PostMapping("/packages/{packageId}/revoke")
    @PreAuthorize("hasAuthority('ota.write')")
    public ApiResponse<Map<String, String>> revokePackage(@PathVariable UUID packageId) {
        service.revokePackage(packageId, Tv6Actor.userId());
        return ApiResponse.of(Map.of("status", "REVOKED"));
    }

    @GetMapping("/deployments")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<List<Map<String, Object>>> deployments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String gatewayCode) {
        return ApiResponse.of(service.deployments(status, gatewayCode));
    }

    @GetMapping("/deployments/{deploymentId}")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<Map<String, Object>> deploymentDetails(@PathVariable UUID deploymentId) {
        return ApiResponse.of(service.deploymentDetails(deploymentId));
    }

    @PostMapping("/deployments")
    @PreAuthorize("hasAuthority('ota.deploy')")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> createDeployment(
            @Valid @RequestBody CreateDeploymentRequest request) {
        UUID deploymentId = service.createDeployment(
                request.packageId(), request.gatewayCode(), request.nodeId(), Tv6Actor.userId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.of(Map.of("deployment_id", deploymentId)));
    }

    @PostMapping("/deployments/{deploymentId}/rollback")
    @PreAuthorize("hasAuthority('ota.deploy')")
    public ApiResponse<Map<String, Object>> rollback(
            @PathVariable UUID deploymentId, @Valid @RequestBody RollbackRequest request) {
        return ApiResponse.of(service.rollback(deploymentId, request.reason(), Tv6Actor.userId()));
    }

    @GetMapping("/agent/next")
    @PreAuthorize("hasAuthority('SCOPE_ota.update')")
    public ApiResponse<Map<String, Object>> nextForGateway(@RequestParam @NotBlank String gatewayCode) {
        return ApiResponse.of(service.nextForGateway(gatewayCode));
    }

    @PatchMapping("/agent/deployments/{deploymentId}")
    @PreAuthorize("hasAuthority('SCOPE_ota.update')")
    public ApiResponse<Map<String, Object>> updateFromAgent(
            @PathVariable UUID deploymentId, @Valid @RequestBody DeploymentUpdateRequest request) {
        return ApiResponse.of(service.updateDeployment(deploymentId, request.toInput()));
    }

    @PostMapping("/agent/deployments/{deploymentId}/rollback-result")
    @PreAuthorize("hasAuthority('SCOPE_ota.update')")
    public ApiResponse<Map<String, Object>> rollbackResultFromAgent(
            @PathVariable UUID deploymentId, @Valid @RequestBody RollbackResultRequest request) {
        return ApiResponse.of(service.completeRollback(
                deploymentId, request.success(), request.message(), Tv6Actor.userId()));
    }

    public record PackageRequest(
            @JsonProperty("package_code") @NotBlank @Size(max = 64)
                    @Pattern(regexp = "^[A-Za-z0-9._-]+$") String packageCode,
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
        PackageInput toInput() {
            return new PackageInput(packageCode, packageType, modelVersionId, version, artifactUri, sha256,
                    signature, sizeBytes, compatibleHardware, minFirmwareVersion, releaseNotes);
        }
    }

    public record CreateDeploymentRequest(
            @JsonProperty("package_id") @NotNull UUID packageId,
            @JsonProperty("gateway_code") @NotBlank @Size(max = 32) String gatewayCode,
            @JsonProperty("node_id") UUID nodeId) {}

    public record DeploymentUpdateRequest(
            @NotBlank String status,
            @JsonProperty("progress_pct") @DecimalMin("0.0") @DecimalMax("100.0") java.math.BigDecimal progressPct,
            @JsonProperty("integrity_ok") Boolean integrityOk,
            @JsonProperty("compatibility_ok") Boolean compatibilityOk,
            String message,
            @Size(max = 64) String sha256) {
        DeploymentUpdate toInput() {
            return new DeploymentUpdate(status, progressPct, integrityOk, compatibilityOk, message, sha256);
        }
    }

    public record RollbackRequest(@NotBlank @Size(max = 1000) String reason) {}

    public record RollbackResultRequest(
            @NotNull Boolean success,
            @NotBlank @Size(max = 1000) String message) {}
}
