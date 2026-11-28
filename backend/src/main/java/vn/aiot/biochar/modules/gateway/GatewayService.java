package vn.aiot.biochar.modules.gateway;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.GatewayDao;
import vn.aiot.biochar.modules.auth.ApiKeyPrincipal;

@Service
public class GatewayService {

    private static final Set<String> REQUIRED_PARAMETERS =
            Set.of("PH", "EC", "MOISTURE", "SOIL_TEMP", "N", "P", "K");

    private final GatewayDao gatewayDao;
    private final UserTransactionService transactions;

    public GatewayService(GatewayDao gatewayDao, UserTransactionService transactions) {
        this.gatewayDao = gatewayDao;
        this.transactions = transactions;
    }

    public IngestResult ingest(ApiKeyPrincipal apiKey, IngestRequest request) {
        if (request.raw() == null || !request.raw().keySet().equals(REQUIRED_PARAMETERS)
                || request.raw().values().stream().anyMatch(value -> value == null)) {
            throw AppException.badRequest("raw phải có đủ các chỉ tiêu PH, EC, MOISTURE, SOIL_TEMP, N, P, K");
        }

        Long readingId = transactions.execute(apiKey.ownerUserId(), "Gateway gửi số đo cảm biến",
                () -> gatewayDao.ingest(request.sensorCode().trim(), request.measuredAt(),
                    request.sequenceNumber(), request.batteryVoltage(), request.rssiDbm(),
                    request.snrDb(), request.raw()));

        return new IngestResult(true, readingId == null, request.sensorCode().trim(), readingId);
    }

    public record IngestRequest(
            String sensorCode,
            OffsetDateTime measuredAt,
            Long sequenceNumber,
            BigDecimal batteryVoltage,
            Integer rssiDbm,
            BigDecimal snrDb,
            Map<String, BigDecimal> raw) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record IngestResult(boolean accepted, boolean duplicate, String sensor_code, Long reading_id) {
    }
}
