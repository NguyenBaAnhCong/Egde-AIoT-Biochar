package vn.aiot.biochar.service;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.dto.request.OtaDeploymentRequest;
import vn.aiot.biochar.dto.response.OtaDeploymentCreatedDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDto;

/** Tạo, theo dõi và rollback đợt triển khai OTA. */
public interface IOtaDeploymentService {

    List<OtaDeploymentDto> getAll(String status, String gatewayCode);

    OtaDeploymentDetailDto getById(UUID deploymentId);

    OtaDeploymentCreatedDto create(OtaDeploymentRequest request, UUID actorId);

    OtaDeploymentDetailDto rollback(UUID deploymentId, String reason, UUID actorId);
}
