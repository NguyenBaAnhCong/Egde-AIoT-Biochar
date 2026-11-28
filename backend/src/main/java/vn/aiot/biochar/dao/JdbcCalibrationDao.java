package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCalibrationDao implements CalibrationDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcCalibrationDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean sensorExists(UUID sensorId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM iot.sensors
                 WHERE sensor_id = ? AND status <> 'REMOVED' AND removed_at IS NULL
                """, Integer.class, sensorId);
        return count != null && count > 0;
    }

    @Override
    public boolean sessionExists(UUID sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM calibration.calibration_sessions WHERE session_id = ?",
                Integer.class, sessionId);
        return count != null && count > 0;
    }

    @Override
    public Map<String, Object> createSession(
            UUID sensorId,
            UUID referenceDeviceId,
            String sessionType,
            OffsetDateTime performedAt,
            UUID actorId,
            BigDecimal ambientTemperatureC,
            String notes) {
        return jdbcTemplate.query("""
                INSERT INTO calibration.calibration_sessions (
                    sensor_id, reference_device_id, session_type, performed_at,
                    performed_by, ambient_temp_c, notes
                )
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING session_id, sensor_id, reference_device_id, session_type,
                          performed_at, performed_by, ambient_temp_c, notes
                """, this::mapRow, sensorId, referenceDeviceId, sessionType, performedAt,
                actorId, ambientTemperatureC, notes).getFirst();
    }

    @Override
    public Map<String, Object> createPoint(
            UUID sessionId,
            String parameterCode,
            BigDecimal referenceValue,
            BigDecimal sensorValue,
            short replicateNumber,
            OffsetDateTime measuredAt) {
        return jdbcTemplate.query("""
                INSERT INTO calibration.calibration_points (
                    session_id, parameter_code, reference_value, sensor_value,
                    replicate_no, measured_at
                )
                VALUES (?, ?, ?, ?, ?, COALESCE(?::timestamptz, now()))
                RETURNING point_id, session_id, parameter_code, reference_value,
                          sensor_value, replicate_no, measured_at
                """, this::mapRow, sessionId, parameterCode, referenceValue, sensorValue,
                replicateNumber, measuredAt).getFirst();
    }

    @Override
    public boolean hasEligiblePointGroups(UUID sessionId) {
        Integer groups = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM (
                    SELECT parameter_code
                      FROM calibration.calibration_points
                     WHERE session_id = ?
                     GROUP BY parameter_code
                    HAVING count(*) >= 2
                ) eligible
                """, Integer.class, sessionId);
        return groups != null && groups > 0;
    }

    @Override
    public void computeResults(UUID sessionId) {
        jdbcTemplate.queryForObject(
                "SELECT calibration.compute_results(?::uuid)", Integer.class, sessionId);
    }

    @Override
    public List<Map<String, Object>> listResults(UUID sessionId) {
        return jdbcTemplate.query("""
                SELECT calibration_result_id, sensor_id, parameter_code, n_points,
                       slope, intercept, r2, rmse, mae, max_abs_error, bias,
                       repeatability_cv_pct, drift_per_day, tolerance, passed, valid_from
                  FROM calibration.calibration_results
                 WHERE session_id = ?
                 ORDER BY parameter_code
                """, this::mapRow, sessionId);
    }

    @Override
    public List<Map<String, Object>> listSessions(UUID sensorId, int limit) {
        return jdbcTemplate.query("""
                SELECT cs.session_id, cs.sensor_id, s.sensor_code,
                       cs.reference_device_id, cs.session_type, cs.performed_at,
                       cs.performed_by, cs.ambient_temp_c, cs.notes
                  FROM calibration.calibration_sessions cs
                  JOIN iot.sensors s ON s.sensor_id = cs.sensor_id
                 WHERE (?::uuid IS NULL OR cs.sensor_id = ?)
                 ORDER BY cs.performed_at DESC
                 LIMIT ?
                """, this::mapRow, sensorId, sensorId, limit);
    }

    private Map<String, Object> mapRow(java.sql.ResultSet resultSet, int rowNumber)
            throws java.sql.SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= resultSet.getMetaData().getColumnCount(); i++) {
            row.put(resultSet.getMetaData().getColumnLabel(i), resultSet.getObject(i));
        }
        return row;
    }
}
