package vn.aiot.biochar.service;

import java.util.Optional;
import java.util.UUID;
import vn.aiot.biochar.dto.request.DeploymentProgressRequest;
import vn.aiot.biochar.dto.request.RollbackResultRequest;
import vn.aiot.biochar.dto.response.OtaAgentTaskDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;

/** Giao tiếp với OTA agent chạy trên gateway (API key scope ota.update). */
public interface IOtaAgentService {

    Optional<OtaAgentTaskDto> next(String gatewayCode);

    OtaDeploymentDetailDto report(UUID deploymentId, DeploymentProgressRequest request, UUID apiKeyId);

    OtaDeploymentDetailDto completeRollback(UUID deploymentId, RollbackResultRequest request, UUID apiKeyId);
}
