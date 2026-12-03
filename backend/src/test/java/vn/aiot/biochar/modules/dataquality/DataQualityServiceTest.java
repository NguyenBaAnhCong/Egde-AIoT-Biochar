package vn.aiot.biochar.modules.dataquality;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.DataQualityDao;
import vn.aiot.biochar.dao.JdbcDataQualityDao;

class DataQualityServiceTest {

    private final DataQualityService service = new DataQualityService(null, null);

    @Test
    void rejectsCheckWindowThatDoesNotIncrease() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.runChecks(UUID.randomUUID(), Map.of(
                        "from", "2026-03-02T00:00:00Z",
                        "to", "2026-03-02T00:00:00Z")));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsUnsupportedCheckDelayBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.runChecks(UUID.randomUUID(), Map.of(
                        "from", "2026-03-01T00:00:00Z",
                        "to", "2026-03-02T00:00:00Z",
                        "max_delay", "1 month")));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsRangeRuleWithInvertedThresholds() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.createRule(UUID.randomUUID(), Map.of(
                        "rule_code", "PH_RANGE_NEW",
                        "name", "Invalid pH range",
                        "rule_type", "RANGE",
                        "parameter_code", "PH",
                        "min_value", 10,
                        "max_value", 3)));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsSensorRuleParametersThatTheQcEngineCannotEvaluate() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.createRule(UUID.randomUUID(), Map.of(
                        "rule_code", "PH_UNKNOWN",
                        "name", "Unknown parameter",
                        "rule_type", "RANGE",
                        "parameter_code", "PH_UNKNOWN",
                        "min_value", 0,
                        "max_value", 14)));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsRuleTypesNotImplementedByTheSensorQcEngine() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.createRule(UUID.randomUUID(), Map.of(
                        "rule_code", "MISSING_PH",
                        "name", "Missing pH",
                        "rule_type", "MISSING",
                        "parameter_code", "PH",
                        "window_minutes", 10)));

        assertEquals(400, exception.status());
    }

    @Test
    void runsMissingSensorChecksAfterRegularSensorChecks() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        UUID checkId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(UUID.class), any(Object[].class))).thenReturn(checkId);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        DataQualityDao dao = new JdbcDataQualityDao(jdbcTemplate);

        assertEquals(checkId, dao.runSensorChecks(
                OffsetDateTime.parse("2026-03-01T00:00:00Z"),
                OffsetDateTime.parse("2026-03-02T00:00:00Z"),
                "7 days",
                actorId));

        InOrder ordered = inOrder(jdbcTemplate);
        ordered.verify(jdbcTemplate).queryForObject(contains("run_sensor_checks"),
                eq(UUID.class), any(Object[].class));
        ordered.verify(jdbcTemplate).queryForObject(contains("run_missing_sensor_checks"),
                eq(Integer.class), any(Object[].class));
    }

    @Test
    void rejectsUnknownIssueActionBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.issueAction(UUID.randomUUID(), 1, "delete", Map.of()));

        assertEquals(400, exception.status());
    }

    @Test
    void bindsRepeatedIssueFiltersAndPaginationParameters() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());
        DataQualityDao dao = new JdbcDataQualityDao(jdbcTemplate);
        dao.countIssues(null, "OPEN", null, null, null, null);
        dao.issues(null, "OPEN", null, null, null, null, 10, 0);

        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForList(
                org.mockito.ArgumentMatchers.contains("ORDER BY i.detected_at"),
                arguments.capture());
        assertEquals(14, arguments.getValue().length);
        assertEquals("OPEN", arguments.getValue()[2]);
        assertEquals("OPEN", arguments.getValue()[3]);
        assertEquals(10, arguments.getValue()[12]);
        assertEquals(0L, arguments.getValue()[13]);
    }
}
