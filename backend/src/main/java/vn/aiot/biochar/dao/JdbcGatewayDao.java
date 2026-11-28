package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.common.exception.AppException;

@Repository
public class JdbcGatewayDao implements GatewayDao {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public JdbcGatewayDao(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public Long ingest(
            String sensorCode,
            OffsetDateTime measuredAt,
            Long sequenceNumber,
            BigDecimal batteryVoltage,
            Integer rssiDbm,
            BigDecimal snrDb,
            Map<String, BigDecimal> raw) {
        UUID sensorId = jdbcTemplate.query("""
                SELECT sensor_id
                  FROM iot.sensors
                 WHERE sensor_code = ?
                   AND status <> 'REMOVED'
                   AND removed_at IS NULL
                """, rs -> rs.next() ? rs.getObject("sensor_id", UUID.class) : null, sensorCode);
        if (sensorId == null) {
            throw AppException.notFound("Không tìm thấy cảm biến");
        }

        return jdbcTemplate.queryForObject("""
                SELECT iot.ingest_reading(
                    ?::uuid, ?::timestamptz, ?::jsonb, ?::bigint,
                    ?::numeric, ?::smallint, ?::numeric
                )
                """, Long.class, sensorId, measuredAt, toJson(raw),
                sequenceNumber, batteryVoltage, rssiDbm, snrDb);
    }

    private String toJson(Map<String, BigDecimal> raw) {
        try {
            return jsonMapper.writeValueAsString(raw);
        } catch (JacksonException exception) {
            throw AppException.badRequest("Dữ liệu raw không hợp lệ");
        }
    }
}
