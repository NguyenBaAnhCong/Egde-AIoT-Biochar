package vn.aiot.biochar.modules.devices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.DeviceDao;

class DeviceServiceTest {

    @Test
    void rejectsReadingLimitsOutsideTheSupportedRangeBeforeQuerying() {
        DeviceDao deviceDao = mock(DeviceDao.class);
        DeviceService service = new DeviceService(deviceDao, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.listReadings(null, null, null, null, null, 501));

        assertEquals(400, exception.status());
        verifyNoInteractions(deviceDao);
    }

    @Test
    void rejectsAnInvertedReadingTimeRangeBeforeQuerying() {
        DeviceDao deviceDao = mock(DeviceDao.class);
        DeviceService service = new DeviceService(deviceDao, null);
        OffsetDateTime from = OffsetDateTime.parse("2025-01-02T00:00:00Z");
        OffsetDateTime to = OffsetDateTime.parse("2025-01-01T00:00:00Z");

        AppException exception = assertThrows(
                AppException.class,
                () -> service.listReadings(null, UUID.randomUUID(), null, from, to, 100));

        assertEquals(400, exception.status());
        verifyNoInteractions(deviceDao);
    }
}
