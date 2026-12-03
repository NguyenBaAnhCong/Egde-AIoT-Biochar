package vn.aiot.biochar.dao.impl;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.OffsetDateTime;
import vn.aiot.biochar.entity.Tv5AlertRule;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dao.ITv5AlertDao;

@Repository
public class Tv5AlertDaoImpl implements ITv5AlertDao {
    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public Tv5AlertDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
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
    public UUID createAlertRule(Tv5AlertRule rule, UUID actorId) {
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
    public int updateAlertRule(UUID ruleId, Tv5AlertRule rule) {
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
