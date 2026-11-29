package vn.aiot.biochar.dao.impl;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IModelMetricDao;
import vn.aiot.biochar.entity.ModelAcceptance;
import vn.aiot.biochar.entity.ModelMetric;

@Repository
public class ModelMetricDaoImpl implements IModelMetricDao {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public ModelMetricDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void upsert(UUID modelVersionId, List<ModelMetric> metrics) {
        String sql = """
                INSERT INTO ml.model_metrics (
                    model_version_id, dataset_version_id, split, environment, metric_name, metric_value, per_class
                )
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb)
                ON CONFLICT (model_version_id, split, environment, metric_name)
                DO UPDATE SET dataset_version_id = EXCLUDED.dataset_version_id,
                              metric_value = EXCLUDED.metric_value,
                              per_class = EXCLUDED.per_class,
                              evaluated_at = now()
                """;
        List<Object[]> arguments = metrics.stream()
                .map(metric -> new Object[] {
                    modelVersionId, metric.datasetVersionId(), metric.split(), metric.environment(),
                    metric.metricName(), metric.metricValue(), json(metric.perClass())
                })
                .toList();
        jdbcTemplate.batchUpdate(sql, arguments);
    }

    @Override
    public List<ModelAcceptance> getAcceptance(UUID modelVersionId) {
        return jdbcTemplate.query("""
                SELECT model_code, task_type, version, status, model_version_id, accuracy, precision, recall, f1,
                       n_inferences, latency_ms_avg, latency_ms_p95, accuracy_ok, precision_ok, recall_ok,
                       f1_ok, latency_ok, passed
                FROM ml.v_model_acceptance
                WHERE model_version_id = ?
                """, (rs, rowNum) -> new ModelAcceptance(rs.getString("model_code"), rs.getString("task_type"),
                rs.getString("version"), rs.getString("status"), rs.getObject("model_version_id", UUID.class),
                rs.getBigDecimal("accuracy"), rs.getBigDecimal("precision"), rs.getBigDecimal("recall"),
                rs.getBigDecimal("f1"), rs.getObject("n_inferences", Long.class), rs.getBigDecimal("latency_ms_avg"),
                rs.getBigDecimal("latency_ms_p95"), rs.getObject("accuracy_ok", Boolean.class),
                rs.getObject("precision_ok", Boolean.class), rs.getObject("recall_ok", Boolean.class),
                rs.getObject("f1_ok", Boolean.class), rs.getObject("latency_ok", Boolean.class),
                rs.getObject("passed", Boolean.class)), modelVersionId);
    }

    private String json(Object value) {
        if (value == null) {
            return "null";
        }
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Không thể chuyển per_class thành JSON.", exception);
        }
    }
}
