package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface Tv5Dao {

    record AlertRule(
            String code,
            String name,
            String source,
            String parameter,
            String condition,
            BigDecimal low,
            BigDecimal high,
            List<String> classes,
            int windowMinutes,
            int cooldownMinutes,
            String severity,
            UUID plotId,
            String recommendationCategory,
            String recommendation,
            boolean active) {
    }

    List<Map<String, Object>> sqiPlots();

    List<Map<String, Object>> sqiScores(UUID plotId, UUID definitionId, LocalDate from, LocalDate to);

    List<Map<String, Object>> sqiScore(UUID scoreId);

    List<Map<String, Object>> sqiDefinitions();

    List<Map<String, Object>> sqiIndicators();

    List<Map<String, Object>> sqiClasses();

    List<Map<String, Object>> sqiDatasets();

    List<Map<String, Object>> parameters();

    List<Map<String, Object>> soilHealthLabels();

    List<Map<String, Object>> sqiComparison(UUID definitionId);

    UUID createSqiDefinition(String code, String name, BigDecimal coverage, String description);

    UUID createSqiIndicator(
            UUID definitionId, String parameter, String source, String function,
            BigDecimal lower, BigDecimal upper, BigDecimal optimumLow, BigDecimal optimumHigh);

    void createSqiWeight(UUID definitionId, UUID indicatorId, BigDecimal weight);

    void createSqiClass(UUID definitionId, String classCode, BigDecimal min, BigDecimal max);

    boolean canActivateSqiDefinition(UUID definitionId);

    void lockSqiOperations();

    void retireActiveSqiDefinitions();

    void activateSqiDefinition(UUID definitionId, UUID actorId);

    Map<String, Object> sqiDatasetStatus(UUID definitionId, UUID datasetId);

    Integer calculateSqi(UUID definitionId, UUID datasetId);

    Integer assignSqiLabels(UUID definitionId, UUID datasetId);

    Map<String, Object> alertSummary();

    Long countAlerts(String status, String severity, String source);

    List<Map<String, Object>> alerts(String status, String severity, String source, int limit, long offset);

    List<Map<String, Object>> alertRules();

    Map<String, Object> alertRule(UUID ruleId);

    UUID createAlertRule(AlertRule rule, UUID actorId);

    int updateAlertRule(UUID ruleId, AlertRule rule);

    int changeAlert(UUID alertId, String status, UUID actorId, String note);

    int changeRecommendation(UUID recommendationId, String status, UUID actorId);

    void lockAlertEvaluation();

    Integer evaluateAlertRules(OffsetDateTime at);

    List<Map<String, Object>> evaluatedAlerts();

    Map<String, Object> reportOptions();

    Long countReports();

    List<Map<String, Object>> reports(int limit, long offset);

    List<Map<String, Object>> reportKpis();

    Map<String, Object> reportScope(UUID experimentId, UUID treatmentId, UUID seasonId);

    List<Map<String, Object>> reportRows(
            String type, UUID experimentId, UUID treatmentId, UUID seasonId, LocalDate from, LocalDate to);

    UUID createReport(
            String type, String title, UUID experimentId, UUID seasonId, LocalDate from, LocalDate to,
            String parametersJson, String format, UUID actorId);

    int updateReportStatus(UUID reportId, String status, String fileUri, String error);

    Map<String, Object> reportFile(UUID reportId);
}
