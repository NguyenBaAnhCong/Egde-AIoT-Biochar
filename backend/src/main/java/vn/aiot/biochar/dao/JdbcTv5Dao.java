package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class JdbcTv5Dao implements Tv5Dao {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public JdbcTv5Dao(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public List<Map<String, Object>> sqiPlots() {
        return jdbcTemplate.queryForList("""
                SELECT p.plot_id, p.plot_code, site.site_code, d.definition_id, d.version_code,
                       to_char(min(s.period_start) AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS first_day,
                       to_char(max(s.period_start) AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS last_day
                FROM sqi.sqi_scores s
                JOIN sqi.sqi_definitions d USING (definition_id)
                JOIN farm.plots p USING (plot_id)
                JOIN farm.sites site ON site.site_id = p.site_id
                GROUP BY p.plot_id, site.site_code, d.definition_id
                ORDER BY site.site_code, p.plot_code, (d.status = 'ACTIVE') DESC, d.created_at DESC
                """);
    }

    @Override
    public List<Map<String, Object>> sqiScores(UUID plotId, UUID definitionId, LocalDate from, LocalDate to) {
        return jdbcTemplate.queryForList("""
                SELECT s.sqi_score_id, to_char(s.period_start AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS day,
                       s.sqi_value, COALESCE(l.name_vi, s.health_class) AS health_class,
                       s.coverage_pct, s.n_observations, t.treatment_code
                FROM sqi.sqi_scores s
                LEFT JOIN dataset.labels l ON l.label_code = s.health_class AND l.label_set = 'SOIL_HEALTH'
                LEFT JOIN experiment.treatments t USING (treatment_id)
                WHERE s.plot_id = ? AND s.definition_id = ?
                  AND s.period_start >= (?::date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
                  AND s.period_start < ((?::date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
                ORDER BY s.period_start
                """, plotId, definitionId, from, to);
    }

    @Override
    public List<Map<String, Object>> sqiScore(UUID scoreId) {
        return jdbcTemplate.queryForList("""
                SELECT s.sqi_score_id, d.version_code,
                       p.name_vi AS name, i.source, p.unit, x.raw_value, x.score,
                       x.weight, x.weighted_score
                FROM sqi.sqi_scores s
                JOIN sqi.sqi_definitions d USING (definition_id)
                LEFT JOIN sqi.sqi_indicator_scores x USING (sqi_score_id)
                LEFT JOIN sqi.sqi_indicators i ON i.indicator_id = x.indicator_id
                LEFT JOIN ref.parameters p ON p.parameter_code = i.parameter_code
                WHERE s.sqi_score_id = ?
                ORDER BY p.parameter_code
                """, scoreId);
    }

    @Override
    public List<Map<String, Object>> sqiDefinitions() {
        return jdbcTemplate.queryForList("""
                SELECT definition_id, version_code, name, method, min_indicator_coverage_pct,
                       status, valid_from, description, created_at
                FROM sqi.sqi_definitions
                ORDER BY (status = 'ACTIVE') DESC, created_at DESC
                """);
    }

    @Override
    public List<Map<String, Object>> sqiIndicators() {
        return jdbcTemplate.queryForList("""
                SELECT i.definition_id, i.indicator_id, i.parameter_code, p.name_vi, i.source,
                       i.scoring_function, i.lower_limit, i.upper_limit, i.optimum_low,
                       i.optimum_high, w.weight
                FROM sqi.sqi_indicators i
                JOIN sqi.sqi_weights w USING (indicator_id)
                JOIN ref.parameters p USING (parameter_code)
                ORDER BY i.definition_id, i.parameter_code
                """);
    }

    @Override
    public List<Map<String, Object>> sqiClasses() {
        return jdbcTemplate.queryForList("""
                SELECT definition_id, class_code, min_value, max_value
                FROM sqi.sqi_classes
                ORDER BY definition_id, min_value
                """);
    }

    @Override
    public List<Map<String, Object>> sqiDatasets() {
        return jdbcTemplate.queryForList("""
                SELECT dv.dataset_version_id, d.dataset_code, dv.version_no, dv.status
                FROM dataset.dataset_versions dv
                JOIN dataset.datasets d USING (dataset_id)
                WHERE dv.status IN ('BUILT', 'FROZEN')
                ORDER BY d.dataset_code, dv.version_no DESC
                """);
    }

    @Override
    public List<Map<String, Object>> parameters() {
        return jdbcTemplate.queryForList("""
                SELECT parameter_code AS code, name_vi AS name
                FROM ref.parameters
                ORDER BY parameter_code
                """);
    }

    @Override
    public List<Map<String, Object>> soilHealthLabels() {
        return jdbcTemplate.queryForList("""
                SELECT label_code AS code, name_vi AS name
                FROM dataset.labels
                WHERE label_set = 'SOIL_HEALTH'
                ORDER BY class_order
                """);
    }

    @Override
    public List<Map<String, Object>> sqiComparison(UUID definitionId) {
        return jdbcTemplate.queryForList("""
                SELECT v.*
                FROM sqi.v_treatment_comparison v
                JOIN sqi.sqi_definitions d USING (version_code)
                WHERE d.definition_id = ?
                ORDER BY v.treatment_code
                """, definitionId);
    }

    @Override
    public UUID createSqiDefinition(String code, String name, BigDecimal coverage, String description) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO sqi.sqi_definitions
                    (version_code, name, min_indicator_coverage_pct, description)
                VALUES (?, ?, ?, ?)
                RETURNING definition_id
                """, UUID.class, code, name, coverage, description);
    }

    @Override
    public UUID createSqiIndicator(
            UUID definitionId, String parameter, String source, String function,
            BigDecimal lower, BigDecimal upper, BigDecimal optimumLow, BigDecimal optimumHigh) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO sqi.sqi_indicators
                    (definition_id, parameter_code, source, scoring_function, lower_limit, upper_limit,
                     optimum_low, optimum_high)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING indicator_id
                """, UUID.class, definitionId, parameter, source, function, lower, upper,
                optimumLow, optimumHigh);
    }

    @Override
    public void createSqiWeight(UUID definitionId, UUID indicatorId, BigDecimal weight) {
        jdbcTemplate.update("""
                INSERT INTO sqi.sqi_weights (definition_id, indicator_id, weight)
                VALUES (?, ?, ?)
                """, definitionId, indicatorId, weight);
    }

    @Override
    public void createSqiClass(UUID definitionId, String classCode, BigDecimal min, BigDecimal max) {
        int inserted = jdbcTemplate.update("""
                INSERT INTO sqi.sqi_classes (definition_id, class_code, min_value, max_value)
                SELECT ?, label_code, ?, ?
                FROM dataset.labels
                WHERE label_set = 'SOIL_HEALTH' AND label_code = ?
                """, definitionId, min, max, classCode);
        if (inserted == 0) {
            throw new IllegalArgumentException("Không tìm thấy nhãn sức khỏe đất " + classCode);
        }
    }

    @Override
    public boolean canActivateSqiDefinition(UUID definitionId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM sqi.sqi_definitions d
                WHERE d.definition_id = ? AND d.status = 'DRAFT'
                  AND EXISTS (SELECT 1 FROM sqi.sqi_scores s WHERE s.definition_id = d.definition_id)
                """, Integer.class, definitionId);
        return count != null && count > 0;
    }

    @Override
    public void lockSqiOperations() {
        jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(42005, 4)", Object.class);
    }

    @Override
    public void retireActiveSqiDefinitions() {
        jdbcTemplate.update("UPDATE sqi.sqi_definitions SET status = 'RETIRED' WHERE status = 'ACTIVE'");
    }

    @Override
    public void activateSqiDefinition(UUID definitionId, UUID actorId) {
        jdbcTemplate.update("""
                UPDATE sqi.sqi_definitions
                SET status = 'ACTIVE', approved_by = ?, valid_from = current_date
                WHERE definition_id = ?
                """, actorId, definitionId);
    }

    @Override
    public Map<String, Object> sqiDatasetStatus(UUID definitionId, UUID datasetId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT dv.status AS dataset_status, d.status AS definition_status
                FROM dataset.dataset_versions dv
                CROSS JOIN sqi.sqi_definitions d
                WHERE dv.dataset_version_id = ? AND d.definition_id = ?
                FOR UPDATE OF dv
                """, datasetId, definitionId);
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    @Override
    public Integer calculateSqi(UUID definitionId, UUID datasetId) {
        return jdbcTemplate.queryForObject(
                "SELECT sqi.calculate_daily(?, ?) ", Integer.class, definitionId, datasetId);
    }

    @Override
    public Integer assignSqiLabels(UUID definitionId, UUID datasetId) {
        return jdbcTemplate.queryForObject(
                "SELECT sqi.assign_labels(?, ?)", Integer.class, definitionId, datasetId);
    }

    @Override
    public Map<String, Object> alertSummary() {
        return jdbcTemplate.queryForMap("""
                SELECT count(*) FILTER (WHERE status = 'OPEN')::integer AS open,
                       count(*) FILTER (WHERE status <> 'RESOLVED'
                           AND severity IN ('HIGH', 'CRITICAL'))::integer AS urgent,
                       count(*) FILTER (WHERE status = 'RESOLVED')::integer AS resolved
                FROM alert.alerts
                """);
    }

    @Override
    public Long countAlerts(String status, String severity, String source) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM alert.alerts a
                WHERE (?::varchar IS NULL OR a.status = ?)
                  AND (?::varchar IS NULL OR a.severity = ?)
                  AND (?::varchar IS NULL OR a.source = ?)
                """, Long.class, status, status, severity, severity, source, source);
    }

    @Override
    public List<Map<String, Object>> alerts(String status, String severity, String source, int limit, long offset) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT a.alert_id, a.status, a.source, a.severity, a.message, a.evidence::text AS evidence_json,
                       a.created_at, a.resolution_note, p.plot_code,
                       ack.full_name AS acknowledged_by, a.acknowledged_at,
                       resolver.full_name AS resolved_by, a.resolved_at,
                       COALESCE(recos.items, '[]')::text AS recommendations_json
                FROM alert.alerts a
                LEFT JOIN farm.plots p USING (plot_id)
                LEFT JOIN iam.users ack ON ack.user_id = a.acknowledged_by
                LEFT JOIN iam.users resolver ON resolver.user_id = a.resolved_by
                LEFT JOIN LATERAL (
                    SELECT jsonb_agg(jsonb_build_object(
                        'id', r.recommendation_id, 'action', r.action_text, 'status', r.status,
                        'rationale', r.rationale, 'decidedBy', u.full_name, 'decidedAt', r.decided_at
                    ) ORDER BY r.priority, r.created_at) AS items
                    FROM alert.recommendations r
                    LEFT JOIN iam.users u ON u.user_id = r.decided_by
                    WHERE r.alert_id = a.alert_id
                ) recos ON true
                WHERE (?::varchar IS NULL OR a.status = ?)
                  AND (?::varchar IS NULL OR a.severity = ?)
                  AND (?::varchar IS NULL OR a.source = ?)
                ORDER BY a.created_at DESC, a.alert_id
                LIMIT ? OFFSET ?
                """, status, status, severity, severity, source, source, limit, offset);
        for (Map<String, Object> row : rows) {
            row.put("evidence", readJson(row.remove("evidence_json")));
            Object recommendations = readJson(row.remove("recommendations_json"));
            row.put("recommendations", recommendations == null ? List.of() : recommendations);
        }
        return rows;
    }

    @Override
    public List<Map<String, Object>> alertRules() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT rule_id, rule_code, name, source, parameter_code, condition,
                       threshold_low, threshold_high, array_to_json(class_values)::text AS class_values_json,
                       window_minutes, cooldown_minutes, severity, plot_id,
                       recommendation_category, recommendation_template, is_active, created_by, created_at
                FROM alert.alert_rules
                ORDER BY rule_code
                """);
        rows.forEach(this::decodeClassValues);
        return rows;
    }

    @Override
    public Map<String, Object> alertRule(UUID ruleId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT rule_id, rule_code, name, source, parameter_code, condition,
                       threshold_low, threshold_high, array_to_json(class_values)::text AS class_values_json,
                       window_minutes, cooldown_minutes, severity, plot_id,
                       recommendation_category, recommendation_template, is_active, created_by, created_at
                FROM alert.alert_rules
                WHERE rule_id = ?
                """, ruleId);
        if (rows.isEmpty()) {
            return Map.of();
        }
        decodeClassValues(rows.getFirst());
        return rows.getFirst();
    }

    @Override
    public UUID createAlertRule(AlertRule rule, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO alert.alert_rules
                    (rule_code, name, source, parameter_code, condition, threshold_low, threshold_high,
                     class_values, window_minutes, cooldown_minutes, severity, recommendation_category,
                     recommendation_template, is_active, created_by, plot_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING rule_id
                """, UUID.class, rule.code(), rule.name(), rule.source(), rule.parameter(), rule.condition(),
                rule.low(), rule.high(), rule.classes() == null ? null : rule.classes().toArray(String[]::new),
                rule.windowMinutes(), rule.cooldownMinutes(), rule.severity(), rule.recommendationCategory(),
                rule.recommendation(), rule.active(), actorId, rule.plotId());
    }

    @Override
    public int updateAlertRule(UUID ruleId, AlertRule rule) {
        return jdbcTemplate.update("""
                UPDATE alert.alert_rules
                SET rule_code = ?, name = ?, source = ?, parameter_code = ?, condition = ?,
                    threshold_low = ?, threshold_high = ?, class_values = ?, window_minutes = ?,
                    cooldown_minutes = ?, severity = ?, recommendation_category = ?,
                    recommendation_template = ?, is_active = ?, plot_id = ?
                WHERE rule_id = ?
                """, rule.code(), rule.name(), rule.source(), rule.parameter(), rule.condition(),
                rule.low(), rule.high(), rule.classes() == null ? null : rule.classes().toArray(String[]::new),
                rule.windowMinutes(), rule.cooldownMinutes(), rule.severity(), rule.recommendationCategory(),
                rule.recommendation(), rule.active(), rule.plotId(), ruleId);
    }

    @Override
    public int changeAlert(UUID alertId, String status, UUID actorId, String note) {
        if ("ACK".equals(status)) {
            return jdbcTemplate.update("""
                    UPDATE alert.alerts
                    SET status = 'ACK', acknowledged_by = ?, acknowledged_at = now()
                    WHERE alert_id = ? AND status = 'OPEN'
                    """, actorId, alertId);
        }
        return jdbcTemplate.update("""
                UPDATE alert.alerts
                SET status = 'RESOLVED', resolved_by = ?, resolved_at = now(), resolution_note = ?
                WHERE alert_id = ? AND status = 'ACK'
                """, actorId, note, alertId);
    }

    @Override
    public int changeRecommendation(UUID recommendationId, String status, UUID actorId) {
        if ("DONE".equals(status)) {
            return jdbcTemplate.update("""
                    UPDATE alert.recommendations
                    SET status = 'DONE'
                    WHERE recommendation_id = ? AND status = 'ACCEPTED'
                    """, recommendationId);
        }
        return jdbcTemplate.update("""
                UPDATE alert.recommendations
                SET status = ?, decided_by = ?, decided_at = now()
                WHERE recommendation_id = ? AND status = 'PROPOSED'
                """, status, actorId, recommendationId);
    }

    @Override
    public Integer evaluateAlertRules(OffsetDateTime at) {
        return jdbcTemplate.queryForObject(
                "SELECT alert.evaluate_rules(COALESCE(?::timestamptz, now()))",
                Integer.class, at);
    }

    @Override
    public void lockAlertEvaluation() {
        jdbcTemplate.execute("SELECT pg_advisory_xact_lock(42005, 12)");
    }

    @Override
    public List<Map<String, Object>> evaluatedAlerts() {
        return jdbcTemplate.queryForList("""
                SELECT alert_id, severity, message
                FROM alert.alerts
                WHERE xmin = pg_current_xact_id()::xid
                ORDER BY alert_id
                """);
    }

    @Override
    public Map<String, Object> reportOptions() {
        return Map.of(
                "experiments", jdbcTemplate.queryForList("""
                        SELECT experiment_id, experiment_code, title
                        FROM experiment.experiments
                        ORDER BY experiment_code
                        """),
                "treatments", jdbcTemplate.queryForList("""
                        SELECT experiment_id, treatment_id, treatment_code, name
                        FROM experiment.treatments
                        ORDER BY treatment_code
                        """),
                "seasons", jdbcTemplate.queryForList("""
                        SELECT DISTINCT t.experiment_id, s.crop_season_id, s.season_code, p.plot_code
                        FROM experiment.treatment_applications a
                        JOIN experiment.treatments t USING (treatment_id)
                        JOIN farm.crop_seasons s USING (crop_season_id)
                        JOIN farm.plots p ON p.plot_id = s.plot_id
                        ORDER BY t.experiment_id, s.season_code, p.plot_code
                        """));
    }

    @Override
    public Long countReports() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM reporting.reports", Long.class);
    }

    @Override
    public List<Map<String, Object>> reports(int limit, long offset) {
        return jdbcTemplate.queryForList("""
                SELECT report_id, title, report_type, file_format, status, created_at,
                       parameters->>'error' AS error
                FROM reporting.reports
                ORDER BY created_at DESC, report_id
                LIMIT ? OFFSET ?
                """, limit, offset);
    }

    @Override
    public List<Map<String, Object>> reportKpis() {
        return jdbcTemplate.queryForList("""
                SELECT s.*, latest.measured_value
                FROM reporting.v_acceptance_summary s
                JOIN reporting.kpis k USING (kpi_code)
                LEFT JOIN LATERAL (
                    SELECT m.measured_value
                    FROM reporting.kpi_measurements m
                    WHERE m.kpi_id = k.kpi_id AND m.scope_type = 'SYSTEM'
                    ORDER BY m.measured_at DESC, m.measurement_id DESC
                    LIMIT 1
                ) latest ON true
                ORDER BY k.domain, s.kpi_code
                """);
    }

    @Override
    public Map<String, Object> reportScope(UUID experimentId, UUID treatmentId, UUID seasonId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT e.experiment_code, t.treatment_code, s.season_code
                FROM experiment.experiments e
                LEFT JOIN experiment.treatments t
                    ON t.experiment_id = e.experiment_id AND t.treatment_id = ?
                LEFT JOIN farm.crop_seasons s
                    ON s.crop_season_id = ? AND EXISTS (
                        SELECT 1
                        FROM experiment.treatment_applications a
                        JOIN experiment.treatments tr USING (treatment_id)
                        WHERE a.crop_season_id = s.crop_season_id
                          AND tr.experiment_id = e.experiment_id
                          AND (?::uuid IS NULL OR tr.treatment_id = ?)
                    )
                WHERE e.experiment_id = ?
                """, treatmentId, seasonId, treatmentId, treatmentId, experimentId);
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    @Override
    public List<Map<String, Object>> reportRows(
            String type, UUID experimentId, UUID treatmentId, UUID seasonId, LocalDate from, LocalDate to) {
        if ("TECHNICAL".equals(type)) {
            return jdbcTemplate.queryForList("""
                    SELECT t.treatment_code, p.plot_code, d.version_code, count(*)::integer AS n_days,
                           round(avg(s.sqi_value), 4) AS mean_sqi,
                           round(avg(s.coverage_pct), 2) AS mean_coverage
                    FROM sqi.sqi_scores s
                    JOIN experiment.treatments t USING (treatment_id)
                    JOIN farm.plots p USING (plot_id)
                    JOIN sqi.sqi_definitions d USING (definition_id)
                    WHERE t.experiment_id = ?
                      AND (?::uuid IS NULL OR t.treatment_id = ?)
                      AND (?::uuid IS NULL OR EXISTS (
                          SELECT 1
                          FROM experiment.treatment_applications a
                          WHERE a.crop_season_id = ? AND a.treatment_id = t.treatment_id
                            AND a.plot_id = p.plot_id AND a.effective_from <= s.period_start
                            AND (a.effective_to IS NULL OR a.effective_to > s.period_start)
                      ))
                      AND (?::date IS NULL OR s.period_start >=
                           (?::date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh'))
                      AND (?::date IS NULL OR s.period_start <
                           ((?::date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh'))
                    GROUP BY t.treatment_code, p.plot_code, d.version_code
                    ORDER BY t.treatment_code, p.plot_code, d.version_code
                    """, experimentId, treatmentId, treatmentId,
                    seasonId, seasonId, from, from, to, to);
        }
        String measures = "ECONOMIC".equals(type)
                ? "r.yield_t_ha, r.revenue_vnd_ha, r.total_cost_vnd_ha, r.profit_vnd_ha, r.bcr"
                : "r.carbon_sequestered_kg_ha";
        return jdbcTemplate.queryForList("""
                SELECT t.treatment_code, p.plot_code, """ + measures + """
                FROM reporting.economic_results r
                JOIN experiment.treatments t USING (treatment_id)
                LEFT JOIN farm.plots p USING (plot_id)
                WHERE r.experiment_id = ?
                  AND (?::uuid IS NULL OR r.treatment_id = ?)
                  AND (?::uuid IS NULL OR r.crop_season_id = ?)
                ORDER BY t.treatment_code, p.plot_code
                """, experimentId, treatmentId, treatmentId, seasonId, seasonId);
    }

    @Override
    public UUID createReport(
            String type, String title, UUID experimentId, UUID seasonId, LocalDate from, LocalDate to,
            String parametersJson, String format, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO reporting.reports
                    (report_type, title, experiment_id, crop_season_id, period_start, period_end,
                     parameters, file_format, generated_by, status)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, 'GENERATING')
                RETURNING report_id
                """, UUID.class, type, title, experimentId, seasonId, from, to,
                parametersJson, format, actorId);
    }

    @Override
    public int updateReportStatus(UUID reportId, String status, String fileUri, String error) {
        return jdbcTemplate.update("""
                UPDATE reporting.reports
                SET status = ?,
                    file_uri = COALESCE(?, file_uri),
                    generated_at = CASE WHEN ? = 'READY' THEN now() ELSE generated_at END,
                    parameters = CASE WHEN ? IS NULL THEN parameters
                                      ELSE COALESCE(parameters, '{}'::jsonb) || jsonb_build_object('error', ?) END
                WHERE report_id = ?
                """, status, fileUri, status, error, error, reportId);
    }

    @Override
    public Map<String, Object> reportFile(UUID reportId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT report_id, file_format, status, file_uri
                FROM reporting.reports
                WHERE report_id = ? AND status = 'READY'
                """, reportId);
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    private void decodeClassValues(Map<String, Object> row) {
        Object values = readJson(row.remove("class_values_json"));
        row.put("class_values", values);
    }

    private Object readJson(Object value) {
        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }
        try {
            return jsonMapper.readValue(text, Object.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Không thể đọc dữ liệu JSON TV5 từ database.", exception);
        }
    }
}
