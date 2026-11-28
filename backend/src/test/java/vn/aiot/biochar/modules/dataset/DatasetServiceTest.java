package vn.aiot.biochar.modules.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;

class DatasetServiceTest {

    private final DatasetService service = new DatasetService(null, null);

    @Test
    void rejectsInvalidDatasetCodeBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create(UUID.randomUUID(), Map.of(
                        "dataset_code", "not a code",
                        "name", "Soil health")));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsPagingOutsideSupportedBoundsBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.list(Map.of("page", "0")));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsVersionTimeRangeThatDoesNotIncrease() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.createVersion(UUID.randomUUID(), UUID.randomUUID(), Map.of(
                        "time_from", "2026-03-02T00:00:00Z",
                        "time_to", "2026-03-02T00:00:00Z")));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsSplitRatiosThatDoNotSumToOneBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.createVersion(UUID.randomUUID(), UUID.randomUUID(), Map.of(
                        "time_from", "2026-03-01T00:00:00Z",
                        "time_to", "2026-03-02T00:00:00Z",
                        "split_ratio", Map.of("TRAIN", 0.7, "VAL", 0.2, "TEST", 0.2))));

        assertEquals(400, exception.status());
    }

    @Test
    void quotesCsvCellsAndPreventsFormulaInjectionWithoutChangingNumbers() {
        assertEquals("\"field,\"\"value\"\"\"", DatasetService.csvCell("field,\"value\""));
        assertEquals("\"'=1+1\"", DatasetService.csvCell("=1+1"));
        assertEquals("\"-1.25\"", DatasetService.csvCell(new BigDecimal("-1.25")));
    }
}
