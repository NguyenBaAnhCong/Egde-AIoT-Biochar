package vn.aiot.biochar.dao;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.common.exception.AppException;

@Repository
public class JdbcDeviceDao implements DeviceDao {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public JdbcDeviceDao(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public List<Map<String, Object>> listDevices() {
        return jdbcTemplate.query("""
                SELECT g.gateway_id, g.gateway_code, g.hardware_model AS gateway_model,
                       g.latitude AS gateway_latitude, g.longitude AS gateway_longitude,
                       g.status AS gateway_status, g.last_seen_at AS gateway_last_seen_at,
                       n.node_id, n.node_code, n.plot_id, p.plot_code, n.mcu_model,
                       n.latitude AS node_latitude, n.longitude AS node_longitude,
                       p.latitude AS plot_latitude, p.longitude AS plot_longitude,
                       n.status AS node_status, n.last_seen_at AS node_last_seen_at, n.battery_v,
                       s.sensor_id, s.sensor_code, s.sensor_model, s.measured_parameters,
                       s.status AS sensor_status
                  FROM iot.gateways g
                  LEFT JOIN iot.sensor_nodes n
                    ON n.gateway_id = g.gateway_id AND n.status <> 'RETIRED'
                  LEFT JOIN farm.plots p ON p.plot_id = n.plot_id
                  LEFT JOIN iot.sensors s
                    ON s.node_id = n.node_id
                   AND s.status <> 'REMOVED' AND s.removed_at IS NULL
                 WHERE g.status <> 'RETIRED'
                 ORDER BY g.gateway_code, n.node_code, s.sensor_code
                """, mapRow());
    }

    @Override
    public List<Map<String, Object>> listReadings(
            UUID nodeId, UUID sensorId, UUID plotId, java.time.OffsetDateTime from,
            java.time.OffsetDateTime to, int limit) {
        return jdbcTemplate.query("""
                SELECT reading_id, sensor_id, node_id, gateway_id, plot_id,
                       measured_at, received_at, seq_no, ph, ec, soil_moisture, soil_temperature,
                       n, p, k, battery_v, rssi_dbm, snr_db, raw_payload,
                       calibration_applied, quality_status, quality_flags, timestamp_valid
                  FROM iot.sensor_readings
                 WHERE (?::uuid IS NULL OR node_id = ?)
                   AND (?::uuid IS NULL OR sensor_id = ?)
                   AND (?::uuid IS NULL OR plot_id = ?)
                   AND (?::timestamptz IS NULL OR measured_at >= ?)
                   AND (?::timestamptz IS NULL OR measured_at <= ?)
                 ORDER BY measured_at DESC
                 LIMIT ?
                """,
                mapRow(), nodeId, nodeId, sensorId, sensorId, plotId, plotId,
                from, from, to, to, limit);
    }

    @Override
    public boolean nodeExists(UUID nodeId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM iot.sensor_nodes WHERE node_id = ?", Integer.class, nodeId);
        return count != null && count > 0;
    }

    @Override
    public List<Map<String, Object>> listConfigs(UUID nodeId) {
        return jdbcTemplate.query("""
                SELECT config_id, node_id, sensor_id, config_version, sampling_interval_s,
                       lora_spreading_factor, tx_power_dbm, edge_thresholds, valid_from, valid_to,
                       applied_status, created_by
                  FROM iot.sensor_configs
                 WHERE node_id = ?
                 ORDER BY config_version DESC
                """, mapRow(), nodeId);
    }

    @Override
    public boolean sensorBelongsToNode(UUID sensorId, UUID nodeId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM iot.sensors
                 WHERE sensor_id = ? AND node_id = ?
                   AND status <> 'REMOVED' AND removed_at IS NULL
                """, Integer.class, sensorId, nodeId);
        return count != null && count > 0;
    }

    @Override
    public boolean configExists(UUID nodeId, int configVersion) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM iot.sensor_configs
                 WHERE node_id = ? AND config_version = ?
                """, Integer.class, nodeId, configVersion);
        return count != null && count > 0;
    }

    @Override
    public Map<String, Object> createConfig(
            UUID actorId,
            UUID nodeId,
            UUID sensorId,
            int configVersion,
            int samplingIntervalSeconds,
            Integer loraSpreadingFactor,
            Integer txPowerDbm,
            Map<String, Object> edgeThresholds) {
        List<Map<String, Object>> rows = jdbcTemplate.query("""
                INSERT INTO iot.sensor_configs (
                    node_id, sensor_id, config_version, sampling_interval_s,
                    lora_spreading_factor, tx_power_dbm, edge_thresholds, created_by
                )
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                RETURNING config_id, node_id, sensor_id, config_version, sampling_interval_s,
                          lora_spreading_factor, tx_power_dbm, edge_thresholds,
                          valid_from, applied_status
                """, mapRow(), nodeId, sensorId, configVersion,
                samplingIntervalSeconds, loraSpreadingFactor, txPowerDbm,
                toJson(edgeThresholds), actorId);
        if (rows.isEmpty()) {
            throw new IllegalStateException("Không nhận được cấu hình vừa tạo");
        }
        return rows.getFirst();
    }

    private RowMapper<Map<String, Object>> mapRow() {
        return (rs, row) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                String name = rs.getMetaData().getColumnLabel(i);
                Object value = rs.getObject(i);
                if (value instanceof java.sql.Array sqlArray) {
                    value = Arrays.asList((Object[]) sqlArray.getArray());
                } else if (value != null && ("raw_payload".equals(name) || "edge_thresholds".equals(name))) {
                    value = fromJson(rs.getString(i));
                }
                values.put(name, value);
            }
            return values;
        };
    }

    private String toJson(Map<String, Object> value) {
        if (value == null) {
            return null;
        }
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw AppException.badRequest("edge_thresholds không phải JSON hợp lệ");
        }
    }

    private Object fromJson(String value) throws java.sql.SQLException {
        try {
            return jsonMapper.readValue(value, Object.class);
        } catch (JacksonException exception) {
            throw new java.sql.SQLException("Không đọc được JSON từ cơ sở dữ liệu", exception);
        }
    }
}
