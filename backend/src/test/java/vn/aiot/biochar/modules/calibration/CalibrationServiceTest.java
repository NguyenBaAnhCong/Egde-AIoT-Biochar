package vn.aiot.biochar.modules.calibration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.CalibrationDao;

class CalibrationServiceTest {

    @Test
    void delegatesSessionListingToDaoAndPreservesResponseShape() {
        CalibrationDao calibrationDao = mock(CalibrationDao.class);
        List<Map<String, Object>> rows = List.of(Map.of("sensor_code", "SENSOR-1"));
        when(calibrationDao.listSessions(null, 25)).thenReturn(rows);
        CalibrationService service = new CalibrationService(calibrationDao, null);

        CalibrationService.SessionList result = service.sessions(null, 25);

        assertEquals(1, result.count());
        assertEquals(rows, result.sessions());
        verify(calibrationDao).listSessions(null, 25);
    }

    @Test
    void rejectsInvalidSessionLimitsBeforeAccessingDao() {
        CalibrationDao calibrationDao = mock(CalibrationDao.class);
        CalibrationService service = new CalibrationService(calibrationDao, null);

        AppException exception = assertThrows(
                AppException.class, () -> service.sessions(null, 101));

        assertEquals(400, exception.status());
        verifyNoInteractions(calibrationDao);
    }
}
