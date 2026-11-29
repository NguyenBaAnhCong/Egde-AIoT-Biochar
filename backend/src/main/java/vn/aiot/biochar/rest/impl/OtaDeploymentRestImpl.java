package vn.aiot.biochar.rest.impl;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.util.Tv6Actor;
import vn.aiot.biochar.dto.request.OtaDeploymentRequest;
import vn.aiot.biochar.dto.request.RollbackRequest;
import vn.aiot.biochar.dto.response.OtaDeploymentCreatedDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDto;
import vn.aiot.biochar.rest.IOtaDeploymentRest;
import vn.aiot.biochar.service.IOtaDeploymentService;

@RestController
@RequestMapping(Tv6Constants.OTA_API + "/deployments")
public class OtaDeploymentRestImpl implements IOtaDeploymentRest {

    private final IOtaDeploymentService deploymentService;

    public OtaDeploymentRestImpl(IOtaDeploymentService deploymentService) {
        this.deploymentService = deploymentService;
    }

    @Override
    @GetMapping
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<List<OtaDeploymentDto>> getAll(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String gatewayCode) {
        return ApiResponse.of(deploymentService.getAll(status, gatewayCode));
    }

    @Override
    @GetMapping("/{deploymentId}")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<OtaDeploymentDetailDto> getById(@PathVariable UUID deploymentId) {
        return ApiResponse.of(deploymentService.getById(deploymentId));
    }

    @Override
    @PostMapping
    @PreAuthorize("hasAuthority('ota.deploy')")
    public ResponseEntity<ApiResponse<OtaDeploymentCreatedDto>> create(
            @Valid @RequestBody OtaDeploymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.of(deploymentService.create(request, Tv6Actor.userId())));
    }

    @Override
    @PostMapping("/{deploymentId}/rollback")
    @PreAuthorize("hasAuthority('ota.deploy')")
    public ApiResponse<OtaDeploymentDetailDto> rollback(
            @PathVariable UUID deploymentId, @Valid @RequestBody RollbackRequest request) {
        return ApiResponse.of(deploymentService.rollback(deploymentId, request.reason(), Tv6Actor.userId()));
    }
}
