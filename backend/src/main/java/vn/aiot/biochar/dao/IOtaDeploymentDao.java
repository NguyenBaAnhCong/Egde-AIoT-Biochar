package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.aiot.biochar.entity.DeploymentEvent;
import vn.aiot.biochar.entity.OtaAgentTask;
import vn.aiot.biochar.entity.OtaDeployment;
import vn.aiot.biochar.wrapper.DeploymentProgress;

public interface IOtaDeploymentDao extends IPaginationSortingDao<UUID, OtaDeployment> {

    Optional<OtaDeployment> findById(UUID deploymentId);

    List<OtaDeployment> find(String status, String gatewayCode, int limit);

    Optional<String> lockStatus(UUID deploymentId);

    List<DeploymentEvent> getEvents(UUID deploymentId);

    boolean hasRunningDeployment(String gatewayCode, UUID nodeId);

    /** Tạo đợt triển khai; rỗng nếu gói không còn RELEASED hoặc gateway không tồn tại. */
    Optional<UUID> createFor(UUID packageId, String gatewayCode, UUID nodeId, UUID actorId);

    int updateProgress(UUID deploymentId, DeploymentProgress progress);

    int setRollbackResult(UUID deploymentId, Boolean success, String message);

    Optional<OtaAgentTask> nextPending(String gatewayCode);
}
