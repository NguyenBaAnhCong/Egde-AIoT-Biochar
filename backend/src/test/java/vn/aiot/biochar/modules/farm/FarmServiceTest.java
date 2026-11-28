package vn.aiot.biochar.modules.farm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.JdbcFarmDao;

class FarmServiceTest {

    private final FarmService service = new FarmService(new JdbcFarmDao(null, null, null));

    @Test
    void rejectsFarmBodiesWithUnsupportedFieldsBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("sites", UUID.randomUUID(), Map.of("unknown", "value")));

        assertEquals(400, exception.status());
        assertEquals("unknown", exception.details().getFirst().field());
    }

    @Test
    void rejectsPlotsWithCoordinatesOutsideTheDatabaseRange() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("plots", UUID.randomUUID(), Map.of(
                        "site_id", UUID.randomUUID().toString(),
                        "plot_code", "P-01",
                        "area_m2", 12,
                        "soil_type", "Feralit",
                        "latitude", 91)));

        assertEquals(400, exception.status());
        assertEquals("latitude", exception.details().getFirst().field());
    }

    @Test
    void rejectsHarvestDateBeforePlantingDate() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("crop-seasons", UUID.randomUUID(), Map.of(
                        "plot_id", UUID.randomUUID().toString(),
                        "crop_id", UUID.randomUUID().toString(),
                        "season_code", "2026-XUAN",
                        "planted_on", LocalDate.parse("2026-03-02").toString(),
                        "harvested_on", LocalDate.parse("2026-03-01").toString())));

        assertEquals(400, exception.status());
        assertEquals("harvested_on", exception.details().getFirst().field());
    }

    @Test
    void rejectsInvalidPagingBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.list("sites", Map.of("page", "0")));

        assertEquals(400, exception.status());
    }
}
