package vn.aiot.biochar.dao;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTv6MlDao implements Tv6MlDao {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public JdbcTv6MlDao(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public List<Map<String, Object>> models() {
        return jdbcTemplate.queryForList("""
                SELECT m.model_id, m.model_code, m.name, m.task_type, m.target, m.algorithm,
                       m.description, m.created_at, count(v.model_version_id) AS version_count,
                       max(v.created_at) AS latest_version_at
                FROM ml.models m
                LEFT JOIN ml.model_versions v USING (model_id)
                GROUP BY m.model_id
                ORDER BY m.created_at DESC, m.model_code
                """);
    }

    @Override
    public Optional<Map<String, Object>> model(UUID modelId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT model_id, model_code, name, task_type, target, algorithm, description, created_at
                FROM ml.models
                WHERE model_id = ?
                """, modelId);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<UUID> modelIdByCode(String modelCode) {
        List<UUID> rows = jdbcTemplate.query(
                "SELECT model_id FROM ml.models WHERE model_code = ?",
                (resultSet, rowNum) -> resultSet.getObject(1, UUID.class),
                modelCode);
        return rows.stream().findFirst();
    }

    @Override
    public List<Map<String, Object>> versions(UUID modelId) {
        return jdbcTemplate.queryForList("""
                SELECT v.model_version_id, v.model_id, v.version, v.dataset_version_id, v.framework,
                       v.quantization, v.artifact_uri, v.artifact_sha256, v.size_kb,
                       v.input_schema::text AS input_schema_json, v.output_schema::text AS output_schema_json,
                       v.hyperparameters::text AS hyperparameters_json, v.target_hardware,
                       v.min_firmware_version, v.status, v.trained_at, v.approved_by, v.approved_at,
                       v.created_at, a.accuracy, a.precision, a.recall, a.f1, a.latency_ms_p95,
                       a.passed
                FROM ml.model_versions v
                LEFT JOIN ml.v_model_acceptance a USING (model_version_id)
                WHERE v.model_id = ?
                ORDER BY v.created_at DESC, v.version DESC
                """, modelId).stream().map(this::decodeJsonFields).toList();
    }

    @Override
    public Optional<Map<String, Object>> modelVersion(UUID modelVersionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT v.model_version_id, v.model_id, m.model_code, m.task_type, v.version,
                       v.artifact_sha256, v.artifact_uri, v.target_hardware, v.min_firmware_version, v.status
                FROM ml.model_versions v
                JOIN ml.models m USING (model_id)
                WHERE v.model_version_id = ?
                """, modelVersionId);
        return rows.stream().findFirst();
    }

    @Override
    public UUID createModel(ModelInput input, UUID ownerId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO ml.models (model_code, name, task_type, target, algorithm, description, owner_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING model_id
                """, UUID.class, input.modelCode(), input.name(), input.taskType(), input.target(),
                input.algorithm(), input.description(), ownerId);
    }

    @Override
    public UUID createVersion(UUID modelId, VersionInput input) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO ml.model_versions (
                    model_id, version, dataset_version_id, framework, quantization, artifact_uri,
                    artifact_sha256, size_kb, input_schema, output_schema, hyperparameters,
                    target_hardware, min_firmware_version, trained_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, now())
                RETURNING model_version_id
                """, UUID.class, modelId, input.version(), input.datasetVersionId(), input.framework(),
                input.quantization(), input.artifactUri(), input.artifactSha256(), input.sizeKb(),
                json(input.inputSchema()), json(input.outputSchema()), json(input.hyperparameters()),
                input.targetHardware(), input.minFirmwareVersion());
    }

    @Override
    public void upsertMetrics(UUID modelVersionId, List<MetricInput> metrics) {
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
    public List<Map<String, Object>> acceptance(UUID modelVersionId) {
        return jdbcTemplate.queryForList("""
                SELECT model_code, task_type, version, status, model_version_id, accuracy, precision, recall, f1,
                       n_inferences, latency_ms_avg, latency_ms_p95, accuracy_ok, precision_ok, recall_ok,
                       f1_ok, latency_ok, passed
                FROM ml.v_model_acceptance
                WHERE model_version_id = ?
                """, modelVersionId);
    }

    @Override
    public void approveVersion(UUID modelVersionId, UUID approverId) {
        jdbcTemplate.query("SELECT ml.approve_model_version(?, ?)", resultSet -> {}, modelVersionId, approverId);
    }

    @Override
    public Optional<UUID> gatewayId(String gatewayCode) {
        List<UUID> rows = jdbcTemplate.query(
                "SELECT gateway_id FROM iot.gateways WHERE gateway_code = ?",
                (resultSet, rowNum) -> resultSet.getObject(1, UUID.class),
                gatewayCode);
        return rows.stream().findFirst();
    }

    @Override
    public List<Map<String, Object>> inferenceResults(
            UUID modelVersionId, String gatewayCode, Boolean anomalous, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT i.inference_id, i.model_version_id, m.model_code, v.version AS model_version,
                       i.gateway_id, g.gateway_code, i.node_id, i.plot_id, i.inferred_at, i.task_type,
                       i.input_record_id, i.input_reading_id, i.input_features::text AS input_features_json,
                       i.prediction::text AS prediction_json, i.predicted_label, i.confidence,
                       i.anomaly_score, i.is_anomaly, i.latency_ms, i.ground_truth_label, i.received_at
                FROM ml.inference_results i
                JOIN ml.model_versions v USING (model_version_id)
                JOIN ml.models m USING (model_id)
                JOIN iot.gateways g USING (gateway_id)
                WHERE 1 = 1
                """);
        List<Object> arguments = new ArrayList<>();
        if (modelVersionId != null) {
            sql.append(" AND i.model_version_id = ?");
            arguments.add(modelVersionId);
        }
        if (gatewayCode != null && !gatewayCode.isBlank()) {
            sql.append(" AND g.gateway_code = ?");
            arguments.add(gatewayCode);
        }
        if (anomalous != null) {
            sql.append(" AND i.is_anomaly = ?");
            arguments.add(anomalous);
        }
        sql.append(" ORDER BY i.inferred_at DESC, i.inference_id DESC LIMIT ?");
        arguments.add(limit);
        return jdbcTemplate.queryForList(sql.toString(), arguments.toArray()).stream()
                .map(this::decodeJsonFields).toList();
    }

    @Override
    public void insertInferenceResults(List<InferenceInput> results) {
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
                    json(result.inputFeatures()), json(result.prediction()), result.predictedLabel(),
                    result.confidence(), result.anomalyScore(), result.isAnomaly(), result.latencyMs(),
                    result.groundTruthLabel()
                })
                .toList();
        jdbcTemplate.batchUpdate(sql, arguments);
    }

    private Map<String, Object> decodeJsonFields(Map<String, Object> row) {
        decodeJsonField(row, "input_schema_json", "input_schema");
        decodeJsonField(row, "output_schema_json", "output_schema");
        decodeJsonField(row, "hyperparameters_json", "hyperparameters");
        decodeJsonField(row, "input_features_json", "input_features");
        decodeJsonField(row, "prediction_json", "prediction");
        return row;
    }

    private void decodeJsonField(Map<String, Object> row, String source, String target) {
        if (row.containsKey(source)) {
            String value = (String) row.remove(source);
            row.put(target, readJson(value));
        }
    }

    private Object readJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return jsonMapper.readValue(value, Object.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Không thể đọc dữ liệu JSON TV6 từ database.", exception);
        }
    }

    private String json(Object value) {
        if (value == null) {
            return "null";
        }
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Không thể chuyển dữ liệu TV6 thành JSON.", exception);
        }
    }
}
