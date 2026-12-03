package vn.aiot.biochar.rest.impl;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.UUID;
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
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.util.Tv6Actor;
import vn.aiot.biochar.dto.request.DeploymentProgressRequest;
import vn.aiot.biochar.dto.request.RollbackResultRequest;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.rest.IOtaAgentRest;
import vn.aiot.biochar.service.IOtaAgentService;

@RestController
@RequestMapping(Tv6Constants.OTA_API + "/agent")
public class OtaAgentRestImpl implements IOtaAgentRest {

    private final IOtaAgentService agentService;

    public OtaAgentRestImpl(IOtaAgentService agentService) {
        this.agentService = agentService;
    }

    @Override
    @GetMapping("/next")
    @PreAuthorize("hasAuthority('SCOPE_ota.update')")
    public ApiResponse<Object> next(@RequestParam @NotBlank String gatewayCode) {
        return ApiResponse.of(agentService.next(gatewayCode).<Object>map(task -> task).orElse(Map.of()));
    }

    @Override
    @PatchMapping("/deployments/{deploymentId}")
    @PreAuthorize("hasAuthority('SCOPE_ota.update')")
    public ApiResponse<OtaDeploymentDetailDto> report(
            @PathVariable UUID deploymentId, @Valid @RequestBody DeploymentProgressRequest request) {
        return ApiResponse.of(agentService.report(deploymentId, request, Tv6Actor.apiKeyId()));
    }

    @Override
    @PostMapping("/deployments/{deploymentId}/rollback-result")
    @PreAuthorize("hasAuthority('SCOPE_ota.update')")
    public ApiResponse<OtaDeploymentDetailDto> rollbackResult(
            @PathVariable UUID deploymentId, @Valid @RequestBody RollbackResultRequest request) {
        return ApiResponse.of(agentService.completeRollback(deploymentId, request, Tv6Actor.apiKeyId()));
    }
}
