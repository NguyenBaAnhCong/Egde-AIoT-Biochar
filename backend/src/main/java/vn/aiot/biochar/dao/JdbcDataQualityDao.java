package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDataQualityDao implements DataQualityDao {

    private static final String ISSUE_COLUMNS = """
            i.issue_id, i.check_id, i.rule_id, i.issue_type, i.source_table, i.source_record_id,
            i.sensor_id, i.plot_id, i.observed_at, i.parameter_code, i.observed_value,
            i.details::text AS details, i.severity, i.status, i.detected_at,
            i.resolved_by, i.resolved_at, s.sensor_code, p.plot_code
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcDataQualityDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<Map<String, Object>> rules() {
        return jdbcTemplate.queryForList("""
                SELECT rule_id, rule_code, name, target, rule_type, parameter_code,
                       min_value, max_value, max_delta, window_minutes, severity,
                       is_active, description
                FROM data_quality.quality_rules
                ORDER BY rule_code
                """);
    }

    @Override
    public Map<String, Object> createRule(
            String ruleCode, String name, String target, String ruleType, String parameterCode,
            BigDecimal minValue, BigDecimal maxValue, BigDecimal maxDelta, Integer windowMinutes,
            String severity, boolean active, String description) {
        return jdbcTemplate.queryForMap("""
                INSERT INTO data_quality.quality_rules
                    (rule_code, name, target, rule_type, parameter_code, min_value, max_value,
                     max_delta, window_minutes, severity, is_active, description)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING rule_id, rule_code, name, target, rule_type, parameter_code,
                          min_value, max_value, max_delta, window_minutes, severity,
                          is_active, description
                """,
                ruleCode, name, target, ruleType, parameterCode, minValue, maxValue,
                maxDelta, windowMinutes, severity, active, description);
    }

    @Override
    public int updateRule(
            UUID ruleId, String name, BigDecimal minValue, BigDecimal maxValue,
            BigDecimal maxDelta, Integer windowMinutes, String severity,
            boolean active, String description) {
        return jdbcTemplate.update("""
                UPDATE data_quality.quality_rules
                SET name = ?, min_value = ?, max_value = ?, max_delta = ?,
                    window_minutes = ?, severity = ?, is_active = ?, description = ?
                WHERE rule_id = ?
                """,
                name, minValue, maxValue, maxDelta, windowMinutes, severity, active, description, ruleId);
    }

    @Override
    public List<Map<String, Object>> rule(UUID ruleId) {
        return jdbcTemplate.queryForList("""
                SELECT rule_id, rule_code, name, target, rule_type, parameter_code,
                       min_value, max_value, max_delta, window_minutes, severity,
                       is_active, description
                FROM data_quality.quality_rules
                WHERE rule_id = ?
                """, ruleId);
    }

    @Override
    public UUID runSensorChecks(OffsetDateTime from, OffsetDateTime to, String maxDelay, UUID actorId) {
        UUID checkId = jdbcTemplate.queryForObject(
                "SELECT data_quality.run_sensor_checks(?, ?, ?::interval, ?) ",
                UUID.class, from, to, maxDelay, actorId);
        jdbcTemplate.queryForObject(
                "SELECT data_quality.run_missing_sensor_checks(?)", Integer.class, checkId);
        return checkId;
    }

    @Override
    public Map<String, Object> check(UUID checkId) {
        return jdbcTemplate.queryForMap("""
                SELECT check_id, target, scope_from, scope_to, started_at, finished_at,
                       records_checked, records_valid, records_suspect, records_invalid,
                       pass_rate_pct, triggered_by, status
                FROM data_quality.quality_checks
                WHERE check_id = ?
                """, checkId);
    }

    @Override
    public List<Map<String, Object>> checks() {
        return jdbcTemplate.queryForList("""
                SELECT check_id, target, scope_from, scope_to, started_at, finished_at,
                       records_checked, records_valid, records_suspect, records_invalid,
                       pass_rate_pct, triggered_by, status
                FROM data_quality.quality_checks
                ORDER BY started_at DESC
                LIMIT 100
                """);
    }

    @Override
    public Long countIssues(
            String type, String status, UUID sensorId, UUID plotId, OffsetDateTime from, OffsetDateTime to) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FROM data_quality.data_issues i
                WHERE (?::varchar IS NULL OR i.issue_type = ?)
                  AND (?::varchar IS NULL OR i.status = ?)
                  AND (?::uuid IS NULL OR i.sensor_id = ?)
                  AND (?::uuid IS NULL OR i.plot_id = ?)
                  AND (?::timestamptz IS NULL OR i.observed_at >= ?)
                  AND (?::timestamptz IS NULL OR i.observed_at < ?)
                """, Long.class,
                type, type, status, status, sensorId, sensorId, plotId, plotId,
                from, from, to, to);
    }

    @Override
    public List<Map<String, Object>> issues(
            String type, String status, UUID sensorId, UUID plotId,
            OffsetDateTime from, OffsetDateTime to, int limit, long offset) {
        return jdbcTemplate.queryForList("""
                SELECT %s
                FROM data_quality.data_issues i
                LEFT JOIN iot.sensors s ON s.sensor_id = i.sensor_id
                LEFT JOIN farm.plots p ON p.plot_id = i.plot_id
                WHERE (?::varchar IS NULL OR i.issue_type = ?)
                  AND (?::varchar IS NULL OR i.status = ?)
                  AND (?::uuid IS NULL OR i.sensor_id = ?)
                  AND (?::uuid IS NULL OR i.plot_id = ?)
                  AND (?::timestamptz IS NULL OR i.observed_at >= ?)
                  AND (?::timestamptz IS NULL OR i.observed_at < ?)
                ORDER BY i.detected_at DESC, i.issue_id DESC
                LIMIT ? OFFSET ?
                """.formatted(ISSUE_COLUMNS),
                type, type, status, status, sensorId, sensorId, plotId, plotId,
                from, from, to, to, limit, offset);
    }

    @Override
    public List<Map<String, Object>> issue(long issueId) {
        return jdbcTemplate.queryForList("""
                SELECT %s
                FROM data_quality.data_issues i
                LEFT JOIN iot.sensors s ON s.sensor_id = i.sensor_id
                LEFT JOIN farm.plots p ON p.plot_id = i.plot_id
                WHERE i.issue_id = ?
                """.formatted(ISSUE_COLUMNS), issueId);
    }

    @Override
    public List<Map<String, Object>> updateIssueStatus(String nextStatus, UUID actorId, long issueId) {
        return jdbcTemplate.queryForList("""
                UPDATE data_quality.data_issues
                SET status = ?, resolved_by = ?, resolved_at = now()
                WHERE issue_id = ? AND status = 'OPEN'
                RETURNING issue_id
                """, nextStatus, actorId, issueId);
    }

    @Override
    public void auditIssue(
            long issueId, String reason, Object oldStatus, String newStatus, UUID actorId, String actorType) {
        jdbcTemplate.update("""
                INSERT INTO data_quality.data_audit
                    (source_table, record_id, action, reason, old_value, new_value, actor_id, actor_type)
                VALUES ('data_quality.data_issues', ?, 'UPDATE', ?,
                        jsonb_build_object('status', ?), jsonb_build_object('status', ?), ?, ?)
                """,
                Long.toString(issueId), reason, oldStatus, newStatus, actorId, actorType);
    }

    @Override
    public Long countAudit(String sourceTable, String recordId) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FROM data_quality.data_audit
                WHERE (?::varchar IS NULL OR source_table = ?)
                  AND (?::varchar IS NULL OR record_id = ?)
                """, Long.class, sourceTable, sourceTable, recordId, recordId);
    }

    @Override
    public List<Map<String, Object>> audit(String sourceTable, String recordId, int limit, long offset) {
        return jdbcTemplate.queryForList("""
                SELECT audit_id, dataset_id, source_table, record_id, action, reason,
                       old_value::text AS old_value, new_value::text AS new_value,
                       actor_id, actor_type, occurred_at
                FROM data_quality.data_audit
                WHERE (?::varchar IS NULL OR source_table = ?)
                  AND (?::varchar IS NULL OR record_id = ?)
                ORDER BY occurred_at DESC, audit_id DESC
                LIMIT ? OFFSET ?
                """,
                sourceTable, sourceTable, recordId, recordId, limit, offset);
    }

    @Override
    public Map<String, Object> readingRange() {
        return jdbcTemplate.queryForMap("""
                SELECT min(measured_at) AS from_at, max(measured_at) + INTERVAL '1 second' AS to_at
                FROM iot.sensor_readings
                """);
    }

    @Override
    public Map<String, Object> stats(OffsetDateTime from, OffsetDateTime to) {
        return jdbcTemplate.queryForMap("""
                SELECT
                    (SELECT count(*)::int FROM iot.sensor_readings
                     WHERE measured_at >= ? AND measured_at < ?) AS observations,
                    (SELECT count(*)::int FROM iot.sensor_readings
                     WHERE measured_at >= ? AND measured_at < ?
                       AND quality_status IN ('VALID', 'CORRECTED')) AS valid,
                    (SELECT count(*)::int FROM iot.sensor_readings
                     WHERE measured_at >= ? AND measured_at < ?
                       AND quality_status = 'INVALID') AS invalid,
                    (SELECT count(*)::int FROM data_quality.data_issues
                     WHERE observed_at >= ? AND observed_at < ? AND issue_type = 'DUPLICATE') AS duplicates,
                    (SELECT count(*)::int FROM data_quality.data_issues
                     WHERE observed_at >= ? AND observed_at < ? AND issue_type = 'MISSING') AS missing,
                    (SELECT count(*)::int FROM data_quality.data_issues
                     WHERE observed_at >= ? AND observed_at < ?
                       AND issue_type IN ('OUT_OF_RANGE', 'SPIKE', 'FLATLINE')) AS outliers
                """,
                from, to, from, to, from, to, from, to, from, to, from, to);
    }

    @Override
    public List<Map<String, Object>> dailyStats(OffsetDateTime from, OffsetDateTime to) {
        return jdbcTemplate.queryForList("""
                SELECT day, sum(expected)::int AS expected, sum(received)::int AS received,
                       sum(valid)::int AS valid, sum(invalid)::int AS invalid,
                       sum(duplicates)::int AS duplicates
                FROM reporting.v_data_collection_daily
                WHERE day >= ? AND day < ?
                GROUP BY day
                ORDER BY day
                """, from, to);
    }

    @Override
    public List<Map<String, Object>> kpis() {
        return jdbcTemplate.queryForList("""
                SELECT kpi_code, name_vi, unit, target_value, current_value, passed
                FROM reporting.v_acceptance_summary
                WHERE kpi_code IN ('ERROR_DUPLICATE_PCT', 'MISSING_AFTER_QC_PCT', 'VALID_OBSERVATIONS')
                ORDER BY kpi_code
                """);
    }

    @Override
    public int correctReading(
            BigDecimal[] corrected, long readingId, OffsetDateTime observedAt) {
        return jdbcTemplate.update("""
                UPDATE iot.sensor_readings
                SET ph = COALESCE(?, ph), ec = COALESCE(?, ec),
                    soil_moisture = COALESCE(?, soil_moisture),
                    soil_temperature = COALESCE(?, soil_temperature),
                    n = COALESCE(?, n), p = COALESCE(?, p), k = COALESCE(?, k),
                    quality_status = 'CORRECTED'
                WHERE reading_id = ? AND measured_at = ?
                """,
                corrected[0], corrected[1], corrected[2], corrected[3],
                corrected[4], corrected[5], corrected[6], readingId, observedAt);
    }
}
