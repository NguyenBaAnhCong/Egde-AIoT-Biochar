package vn.aiot.biochar.dao.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IInferenceResultDao;
import vn.aiot.biochar.entity.InferenceResult;
import vn.aiot.biochar.wrapper.InferenceFilter;

@Repository
public class InferenceResultDaoImpl extends AbstractJdbcDao<UUID, InferenceResult> implements IInferenceResultDao {

    private static final String SELECT = """
            SELECT i.inference_id, i.model_version_id, m.model_code, v.version AS model_version,
                   i.gateway_id, g.gateway_code, i.node_id, i.plot_id, i.inferred_at, i.task_type,
                   i.input_record_id, i.input_reading_id, i.input_features::text AS input_features,
                   i.prediction::text AS prediction, i.predicted_label, i.confidence,
                   i.anomaly_score, i.is_anomaly, i.latency_ms, i.ground_truth_label, i.received_at
            FROM ml.inference_results i
            JOIN ml.model_versions v ON v.model_version_id = i.model_version_id
            JOIN ml.models m ON m.model_id = v.model_id
            JOIN iot.gateways g ON g.gateway_id = i.gateway_id""";

    public InferenceResultDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        super(jdbcTemplate, jsonMapper);
    }

    @Override
    protected String selectSql() {
        return SELECT;
    }

    @Override
    protected String idColumn() {
        return "i.inference_id";
    }

    @Override
    protected Map<String, String> sortColumns() {
        return Map.of("inferred_at", "i.inferred_at", "confidence", "i.confidence",
                "latency_ms", "i.latency_ms", "anomaly_score", "i.anomaly_score");
    }

    @Override
    protected String defaultOrder() {
        return "i.inferred_at DESC, i.inference_id DESC";
    }

    @Override
    protected List<String> searchColumns() {
        return List.of("g.gateway_code", "m.model_code", "i.predicted_label");
    }

    @Override
    protected RowMapper<InferenceResult> rowMapper() {
        return (rs, rowNum) -> new InferenceResult(uuid(rs, "inference_id"), uuid(rs, "model_version_id"),
                rs.getString("model_code"), rs.getString("model_version"), uuid(rs, "gateway_id"),
                rs.getString("gateway_code"), uuid(rs, "node_id"), uuid(rs, "plot_id"), time(rs, "inferred_at"),
                rs.getString("task_type"), uuid(rs, "input_record_id"), longValue(rs, "input_reading_id"),
                readJson(rs.getString("input_features")), readJson(rs.getString("prediction")),
                rs.getString("predicted_label"), rs.getBigDecimal("confidence"), rs.getBigDecimal("anomaly_score"),
                bool(rs, "is_anomaly"), rs.getBigDecimal("latency_ms"), rs.getString("ground_truth_label"),
                time(rs, "received_at"));
    }

    @Override
    public List<InferenceResult> find(InferenceFilter filter) {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
        List<Object> arguments = new ArrayList<>();
        if (filter.modelVersionId() != null) {
            sql.append(" AND i.model_version_id = ?");
            arguments.add(filter.modelVersionId());
        }
        if (filter.gatewayCode() != null && !filter.gatewayCode().isBlank()) {
            sql.append(" AND g.gateway_code = ?");
            arguments.add(filter.gatewayCode());
        }
        if (filter.anomalous() != null) {
            sql.append(" AND i.is_anomaly = ?");
            arguments.add(filter.anomalous());
        }
        sql.append(" ORDER BY ").append(defaultOrder()).append(" LIMIT ?");
        arguments.add(filter.limit());
        return jdbcTemplate.query(sql.toString(), rowMapper(), arguments.toArray());
    }

    @Override
    public void createBatch(List<InferenceResult> results) {
        String sql = """
                INSERT INTO ml.inference_results (
                    model_version_id, gateway_id, node_id, plot_id, inferred_at, task_type,
                    input_record_id, input_reading_id, input_features, prediction, predicted_label,
                    confidence, anomaly_score, is_anomaly, latency_ms, ground_truth_label
                )
                VALUES (?, (SELECT gateway_id FROM iot.gateways WHERE gateway_code = ?), ?, ?, ?, ?,
                        ?, ?, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?, ?)
                """;
        List<Object[]> arguments = results.stream()
                .map(result -> new Object[] {
                    result.modelVersionId(), result.gatewayCode(), result.nodeId(), result.plotId(),
                    result.inferredAt(), result.taskType(), result.inputRecordId(), result.inputReadingId(),
                    writeJson(result.inputFeatures()), writeJson(result.prediction()), result.predictedLabel(),
                    result.confidence(), result.anomalyScore(), result.isAnomaly(), result.latencyMs(),
                    result.groundTruthLabel()
                })
                .toList();
        jdbcTemplate.batchUpdate(sql, arguments);
    }

    @Override
    public InferenceResult create(InferenceResult result) {
        createBatch(List.of(result));
        return result;
    }

    /** Chỉ cho phép bổ sung nhãn thực tế (ground truth) để tính lại độ chính xác ngoài hiện trường. */
    @Override
    public InferenceResult update(InferenceResult result) {
        jdbcTemplate.update("UPDATE ml.inference_results SET ground_truth_label = ? WHERE inference_id = ?",
                result.groundTruthLabel(), result.inferenceId());
        return getById(result.inferenceId());
    }

    @Override
    public void delete(UUID inferenceId) {
        jdbcTemplate.update("DELETE FROM ml.inference_results WHERE inference_id = ?", inferenceId);
    }
}
