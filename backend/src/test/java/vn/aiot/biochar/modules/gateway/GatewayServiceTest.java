package vn.aiot.biochar.modules.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.GatewayDao;

class GatewayServiceTest {

    @Test
    void rejectsRawPayloadsMissingARequiredSensorParameterBeforeDatabaseAccess() {
        GatewayDao gatewayDao = mock(GatewayDao.class);
        GatewayService service = new GatewayService(gatewayDao, null);
        GatewayService.IngestRequest request = new GatewayService.IngestRequest(
                "SENSOR-1",
                OffsetDateTime.parse("2025-01-01T00:00:00Z"),
                null,
                null,
                null,
                null,
                Map.of(
                        "PH", BigDecimal.ONE,
                        "EC", BigDecimal.ONE,
                        "MOISTURE", BigDecimal.ONE,
                        "SOIL_TEMP", BigDecimal.ONE,
                        "N", BigDecimal.ONE,
                        "P", BigDecimal.ONE));

        AppException exception = assertThrows(
                AppException.class, () -> service.ingest(null, request));

        assertEquals(400, exception.status());
        verifyNoInteractions(gatewayDao);
    }
}
