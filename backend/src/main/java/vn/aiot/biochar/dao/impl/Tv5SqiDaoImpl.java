package vn.aiot.biochar.dao.impl;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dao.ITv5SqiDao;

@Repository
public class Tv5SqiDaoImpl implements ITv5SqiDao {
    private final JdbcTemplate jdbcTemplate;

    public Tv5SqiDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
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
}
