package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CalibrationDao {

    boolean sensorExists(UUID sensorId);

    boolean sessionExists(UUID sessionId);

    Map<String, Object> createSession(
        UUID sensorId,
        UUID referenceDeviceId,
        String sessionType,
        OffsetDateTime performedAt,
        UUID actorId,
        BigDecimal ambientTemperatureC,
        String notes);

    Map<String, Object> createPoint(
        UUID sessionId,
        String parameterCode,
        BigDecimal referenceValue,
        BigDecimal sensorValue,
        short replicateNumber,
        OffsetDateTime measuredAt);

    boolean hasEligiblePointGroups(UUID sessionId);

    void computeResults(UUID sessionId);

    List<Map<String, Object>> listResults(UUID sessionId);

    List<Map<String, Object>> listSessions(UUID sensorId, int limit);
}
