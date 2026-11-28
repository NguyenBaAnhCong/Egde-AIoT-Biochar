package vn.aiot.biochar.modules.biochar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.JdbcBiocharDao;

class BiocharServiceTest {

    private final BiocharService service = new BiocharService(new JdbcBiocharDao(null, null, null));

    @Test
    void rejectsGeneratedYieldFieldBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("batches", UUID.randomUUID(), Map.of("yield_pct", 50)));

        assertEquals(400, exception.status());
        assertEquals("yield_pct", exception.details().getFirst().field());
    }

    @Test
    void rejectsFeedstockMassThatIsNotPositive() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("feedstock-batches", UUID.randomUUID(), Map.of(
                        "batch_code", "FS-01",
                        "collected_on", "2026-03-01",
                        "mass_kg", 0)));

        assertEquals(400, exception.status());
        assertEquals("mass_kg", exception.details().getFirst().field());
    }

    @Test
    void rejectsMoistureOutsideTheDatabaseRange() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("feedstock-batches", UUID.randomUUID(), Map.of(
                        "batch_code", "FS-02",
                        "collected_on", "2026-03-01",
                        "mass_kg", 10,
                        "moisture_pct", 101)));

        assertEquals(400, exception.status());
        assertEquals("moisture_pct", exception.details().getFirst().field());
    }

    @Test
    void rejectsBiocharOutputGreaterThanInputBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("batches", UUID.randomUUID(), Map.of(
                        "batch_code", "BC-01",
                        "feedstock_batch_id", UUID.randomUUID().toString(),
                        "produced_on", "2026-03-02",
                        "input_mass_kg", 10,
                        "output_mass_kg", 11)));

        assertEquals(400, exception.status());
        assertEquals("output_mass_kg", exception.details().getFirst().field());
    }

    @Test
    void requiresHeavyMetalResultsBeforeMarkingBiocharPassed() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("batches", UUID.randomUUID(), Map.of(
                        "batch_code", "BC-02",
                        "feedstock_batch_id", UUID.randomUUID().toString(),
                        "produced_on", "2026-03-02",
                        "safety_status", "PASSED")));

        assertEquals(400, exception.status());
        assertEquals("heavy_metals_mg_kg", exception.details().getFirst().field());
    }

    @Test
    void requiresMicrobialFormulaForMicrobialEnrichment() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("enrichment-batches", UUID.randomUUID(), Map.of(
                        "batch_code", "EN-01",
                        "biochar_batch_id", UUID.randomUUID().toString(),
                        "enrichment_type", "MICROBIAL",
                        "started_on", "2026-03-03")));

        assertEquals(400, exception.status());
        assertEquals("microbial_formula", exception.details().getFirst().field());
    }

    @Test
    void requiresNutrientFormulaForNutrientEnrichment() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("enrichment-batches", UUID.randomUUID(), Map.of(
                        "batch_code", "EN-02",
                        "biochar_batch_id", UUID.randomUUID().toString(),
                        "enrichment_type", "NUTRIENT",
                        "started_on", "2026-03-03")));

        assertEquals(400, exception.status());
        assertEquals("nutrient_formula", exception.details().getFirst().field());
    }
}
