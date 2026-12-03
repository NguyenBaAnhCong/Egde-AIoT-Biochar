package vn.aiot.biochar.dao;

import java.util.Optional;
import java.util.UUID;
import vn.aiot.biochar.entity.EdgeDevice;

public interface IEdgeDeviceDao {

    Optional<EdgeDevice> getGateway(String gatewayCode);

    Optional<EdgeDevice> getNode(UUID nodeId, UUID gatewayId);

    void restoreFirmware(String gatewayCode, UUID nodeId, String version);
}
