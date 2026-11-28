package vn.aiot.biochar.modules.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.JdbcExperimentDao;

class ExperimentServiceTest {

    private final ExperimentService service = new ExperimentService(new JdbcExperimentDao(null, null));

    @Test
    void rejectsUnsupportedExperimentFieldsBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("experiments", UUID.randomUUID(), Map.of("unknown", "value")));

        assertEquals(400, exception.status());
        assertEquals("unknown", exception.details().getFirst().field());
    }

    @Test
    void rejectsInvalidExperimentStatusBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("experiments", UUID.randomUUID(), Map.of(
                        "site_id", UUID.randomUUID().toString(),
                        "experiment_code", "EXP-01",
                        "title", "Thử nghiệm",
                        "started_on", "2026-03-01",
                        "status", "UNKNOWN")));

        assertEquals(400, exception.status());
        assertEquals("status", exception.details().getFirst().field());
    }

    @Test
    void rejectsControlTreatmentsWithNonzeroBiocharDoseBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("treatments", UUID.randomUUID(), Map.of(
                        "experiment_id", UUID.randomUUID().toString(),
                        "treatment_code", "TRT-01",
                        "name", "Đối chứng",
                        "biochar_dose_kg_m2", 1.5,
                        "control_flag", true)));

        assertEquals(400, exception.status());
        assertEquals("control_flag", exception.details().getFirst().field());
    }

    @Test
    void rejectsTreatmentsWithNegativeBiocharDoseBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("treatments", UUID.randomUUID(), Map.of(
                        "experiment_id", UUID.randomUUID().toString(),
                        "treatment_code", "TRT-02",
                        "name", "Nghiệm thức",
                        "biochar_dose_kg_m2", -1)));

        assertEquals(400, exception.status());
        assertEquals("biochar_dose_kg_m2", exception.details().getFirst().field());
    }

    @Test
    void rejectsTreatmentApplicationsWithInvalidEffectiveTimestampsBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("treatment-applications", UUID.randomUUID(), Map.of(
                        "treatment_id", UUID.randomUUID().toString(),
                        "plot_id", UUID.randomUUID().toString(),
                        "applied_on", "2026-03-01",
                        "effective_from", "not-a-timestamp")));

        assertEquals(400, exception.status());
        assertEquals("effective_from", exception.details().getFirst().field());
    }

    @Test
    void rejectsGrowthStageOrdersOutsideTheSmallintRangeBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("growth-stages", UUID.randomUUID(), Map.of(
                        "crop_id", UUID.randomUUID().toString(),
                        "stage_code", "FLOWERING",
                        "name_vi", "Ra hoa",
                        "stage_order", 32768)));

        assertEquals(400, exception.status());
        assertEquals("stage_order", exception.details().getFirst().field());
    }

    @Test
    void rejectsGrowthStageEndTimesBeforeTheirStartTimesBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("plot-growth-stages", UUID.randomUUID(), Map.of(
                        "crop_season_id", UUID.randomUUID().toString(),
                        "growth_stage_id", UUID.randomUUID().toString(),
                        "started_at", "2026-03-02T00:00:00Z",
                        "ended_at", "2026-03-01T00:00:00Z")));

        assertEquals(400, exception.status());
        assertEquals("ended_at", exception.details().getFirst().field());
    }
}
