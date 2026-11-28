package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface DataQualityDao {

    List<Map<String, Object>> rules();

    Map<String, Object> createRule(
        String ruleCode, String name, String target, String ruleType, String parameterCode,
        BigDecimal minValue, BigDecimal maxValue, BigDecimal maxDelta, Integer windowMinutes,
        String severity, boolean active, String description);

    int updateRule(
        UUID ruleId, String name, BigDecimal minValue, BigDecimal maxValue,
        BigDecimal maxDelta, Integer windowMinutes, String severity,
        boolean active, String description);

    List<Map<String, Object>> rule(UUID ruleId);

    UUID runSensorChecks(OffsetDateTime from, OffsetDateTime to, String maxDelay, UUID actorId);

    Map<String, Object> check(UUID checkId);

    List<Map<String, Object>> checks();

    Long countIssues(
        String type, String status, UUID sensorId, UUID plotId, OffsetDateTime from, OffsetDateTime to);

    List<Map<String, Object>> issues(
        String type, String status, UUID sensorId, UUID plotId,
        OffsetDateTime from, OffsetDateTime to, int limit, long offset);

    List<Map<String, Object>> issue(long issueId);

    List<Map<String, Object>> updateIssueStatus(String nextStatus, UUID actorId, long issueId);

    void auditIssue(
        long issueId, String reason, Object oldStatus, String newStatus, UUID actorId, String actorType);

    Long countAudit(String sourceTable, String recordId);

    List<Map<String, Object>> audit(String sourceTable, String recordId, int limit, long offset);

    Map<String, Object> readingRange();

    Map<String, Object> stats(OffsetDateTime from, OffsetDateTime to);

    List<Map<String, Object>> dailyStats(OffsetDateTime from, OffsetDateTime to);

    List<Map<String, Object>> kpis();

    int correctReading(
        BigDecimal[] corrected, long readingId, OffsetDateTime observedAt);
}
