package vn.aiot.biochar.rest;

import java.util.UUID;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dto.request.DeploymentProgressRequest;
import vn.aiot.biochar.dto.request.RollbackResultRequest;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;

/** REST cho OTA agent trên gateway — /api/v1/ota/agent. */
public interface IOtaAgentRest {

    /** Trả về việc OTA tiếp theo, hoặc đối tượng rỗng {} khi gateway không có việc. */
    ApiResponse<Object> next(String gatewayCode);

    ApiResponse<OtaDeploymentDetailDto> report(UUID deploymentId, DeploymentProgressRequest request);

    ApiResponse<OtaDeploymentDetailDto> rollbackResult(UUID deploymentId, RollbackResultRequest request);
}
