package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface DeviceDao {

    List<Map<String, Object>> listDevices();

    List<Map<String, Object>> listReadings(
        UUID nodeId, UUID sensorId, UUID plotId, java.time.OffsetDateTime from, java.time.OffsetDateTime to, int limit);

    boolean nodeExists(UUID nodeId);

    List<Map<String, Object>> listConfigs(UUID nodeId);

    boolean sensorBelongsToNode(UUID sensorId, UUID nodeId);

    boolean configExists(UUID nodeId, int configVersion);

    Map<String, Object> createConfig(
        UUID actorId,
        UUID nodeId,
        UUID sensorId,
        int configVersion,
        int samplingIntervalSeconds,
        Integer loraSpreadingFactor,
        Integer txPowerDbm,
        Map<String, Object> edgeThresholds);
}
