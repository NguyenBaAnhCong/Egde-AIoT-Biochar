package vn.aiot.biochar.rest;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dto.request.OtaDeploymentRequest;
import vn.aiot.biochar.dto.request.RollbackRequest;
import vn.aiot.biochar.dto.response.OtaDeploymentCreatedDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDto;

/** REST đợt triển khai OTA — /api/v1/ota/deployments. */
public interface IOtaDeploymentRest {

    ApiResponse<List<OtaDeploymentDto>> getAll(String status, String gatewayCode);

    ApiResponse<OtaDeploymentDetailDto> getById(UUID deploymentId);

    ResponseEntity<ApiResponse<OtaDeploymentCreatedDto>> create(OtaDeploymentRequest request);

    ApiResponse<OtaDeploymentDetailDto> rollback(UUID deploymentId, RollbackRequest request);
}
