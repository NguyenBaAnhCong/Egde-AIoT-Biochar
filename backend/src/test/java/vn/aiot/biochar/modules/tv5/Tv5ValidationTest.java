package vn.aiot.biochar.modules.tv5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dto.request.Tv5AlertRuleRequest;
import vn.aiot.biochar.dto.request.Tv5AlertStatusRequest;
import vn.aiot.biochar.dto.request.Tv5ReportRequest;
import vn.aiot.biochar.dto.request.Tv5SqiDefinitionRequest;
import vn.aiot.biochar.dto.response.Tv5ReportCreated;
import vn.aiot.biochar.dto.response.Tv5SqiDefinitionCreated;

class Tv5ValidationTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void keepsResponseFieldNamesUsedByTheBrowser() {
        UUID id = UUID.randomUUID();
        var report = json.readTree(json.writeValueAsString(new Tv5ReportCreated(id, "READY")));
        var definition = json.readTree(json.writeValueAsString(new Tv5SqiDefinitionCreated(id)));

        assertEquals(id.toString(), report.path("report_id").asString());
        assertEquals("READY", report.path("status").asString());
        assertEquals(id.toString(), definition.path("definition_id").asString());
    }

    @Test
    void rejectsSqiClassificationRangesWithAGapBeforeDatabaseAccess() {
        Tv5SqiService service = new Tv5SqiService(null, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.createDefinition(UUID.randomUUID(), json.convertValue(Map.of(
                        "code", "SQI-TEST",
                        "name", "Invalid SQI classes",
                        "coverage", 80,
                        "indicators", List.of(Map.of(
                                "parameter_code", "PH",
                                "source", "SENSOR",
                                "scoring_function", "MORE_IS_BETTER",
                                "lower_limit", 0,
                                "upper_limit", 14,
                                "weight", 1)),
                        "classes", List.of(
                                Map.of("class_code", "VERY_GOOD", "min_value", 0, "max_value", 0.4),
                                Map.of("class_code", "GOOD", "min_value", 0.5, "max_value", 1.0001))), Tv5SqiDefinitionRequest.class)));

        assertEquals(400, exception.status());
    }

    @Test
    void requiresResolutionNoteBeforeOpeningTransaction() {
        Tv5AlertService service = new Tv5AlertService(null, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.changeAlert(UUID.randomUUID(), UUID.randomUUID(),
                        new Tv5AlertStatusRequest("RESOLVED", null)));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsUnsupportedAlertSourceBeforeDatabaseAccess() {
        Tv5AlertService service = new Tv5AlertService(null, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.createRule(UUID.randomUUID(), json.convertValue(Map.of(
                        "code", "DQ_RULE",
                        "name", "Unsupported source",
                        "source", "DATA_QUALITY",
                        "condition", "GT",
                        "severity", "HIGH",
                        "high", 1), Tv5AlertRuleRequest.class)));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsReportDateRangeInReverseOrderBeforeDatabaseAccess() {
        Tv5ReportService service = new Tv5ReportService(null, null, null, ".", "");

        AppException exception = assertThrows(
                AppException.class,
                () -> service.create(UUID.randomUUID(), json.convertValue(Map.of(
                        "type", "TECHNICAL",
                        "format", "PDF",
                        "experiment", UUID.randomUUID().toString(),
                        "from", "2026-03-02",
                        "to", "2026-03-01"), Tv5ReportRequest.class)));

        assertEquals(400, exception.status());
    }
}
