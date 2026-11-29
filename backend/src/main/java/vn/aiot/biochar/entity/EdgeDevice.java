package vn.aiot.biochar.entity;

import java.util.UUID;

public record EdgeDevice(
        UUID gatewayId,
        String gatewayCode,
        UUID nodeId,
        String nodeCode,
        String hardwareModel,
        String firmwareVersion,
        UUID currentModelVersionId,
        String status) {

    public boolean isNode() {
        return nodeId != null;
    }
}
