package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

public interface GatewayDao {

    Long ingest(
        String sensorCode,
        OffsetDateTime measuredAt,
        Long sequenceNumber,
        BigDecimal batteryVoltage,
        Integer rssiDbm,
        BigDecimal snrDb,
        Map<String, BigDecimal> raw);
}
