package vn.aiot.biochar.dao.impl;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IModelVersionDao;
import vn.aiot.biochar.entity.ModelVersion;

@Repository
public class ModelVersionDaoImpl extends AbstractJdbcDao<UUID, ModelVersion> implements IModelVersionDao {

    private static final String SELECT = """
            SELECT v.model_version_id, v.model_id, m.model_code, m.task_type, v.version,
                   v.dataset_version_id, v.framework, v.quantization, v.artifact_uri, v.artifact_sha256,
                   v.size_kb, v.input_schema::text AS input_schema, v.output_schema::text AS output_schema,
                   v.hyperparameters::text AS hyperparameters, v.target_hardware, v.min_firmware_version,
                   v.status, v.trained_at, v.approved_by, v.approved_at, v.created_at,
                   a.accuracy, a.precision, a.recall, a.f1, a.latency_ms_p95, a.passed
            FROM ml.model_versions v
            JOIN ml.models m ON m.model_id = v.model_id
            LEFT JOIN ml.v_model_acceptance a ON a.model_version_id = v.model_version_id""";

    public ModelVersionDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        super(jdbcTemplate, jsonMapper);
    }

    @Override
    protected String selectSql() {
        return SELECT;
    }

    @Override
    protected String idColumn() {
        return "v.model_version_id";
    }

    @Override
    protected Map<String, String> sortColumns() {
        return Map.of("version", "v.version", "status", "v.status", "created_at", "v.created_at");
    }

    @Override
    protected String defaultOrder() {
        return "v.created_at DESC, v.version DESC";
    }

    @Override
    protected List<String> searchColumns() {
        return List.of("m.model_code", "v.version", "v.status");
    }

    @Override
    protected RowMapper<ModelVersion> rowMapper() {
        return (rs, rowNum) -> new ModelVersion(uuid(rs, "model_version_id"), uuid(rs, "model_id"),
                rs.getString("model_code"), rs.getString("task_type"), rs.getString("version"),
                uuid(rs, "dataset_version_id"), rs.getString("framework"), rs.getString("quantization"),
                rs.getString("artifact_uri"), rs.getString("artifact_sha256"), rs.getBigDecimal("size_kb"),
                readJson(rs.getString("input_schema")), readJson(rs.getString("output_schema")),
                readJson(rs.getString("hyperparameters")), rs.getString("target_hardware"),
                rs.getString("min_firmware_version"), rs.getString("status"), time(rs, "trained_at"),
                uuid(rs, "approved_by"), time(rs, "approved_at"), time(rs, "created_at"),
                rs.getBigDecimal("accuracy"), rs.getBigDecimal("precision"), rs.getBigDecimal("recall"),
                rs.getBigDecimal("f1"), rs.getBigDecimal("latency_ms_p95"), bool(rs, "passed"));
    }

    @Override
    public Optional<ModelVersion> findById(UUID modelVersionId) {
        return Optional.ofNullable(getById(modelVersionId));
    }

    @Override
    public List<ModelVersion> getByModelId(UUID modelId) {
        return jdbcTemplate.query(SELECT + " WHERE v.model_id = ? ORDER BY " + defaultOrder(), rowMapper(), modelId);
    }

    @Override
    public void approve(UUID modelVersionId, UUID approverId) {
        jdbcTemplate.query("SELECT ml.approve_model_version(?, ?)", rs -> { }, modelVersionId, approverId);
    }

    @Override
    public ModelVersion create(ModelVersion version) {
        UUID id = jdbcTemplate.queryForObject("""
                INSERT INTO ml.model_versions (
                    model_id, version, dataset_version_id, framework, quantization, artifact_uri,
                    artifact_sha256, size_kb, input_schema, output_schema, hyperparameters,
                    target_hardware, min_firmware_version, trained_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, now())
                RETURNING model_version_id
                """, UUID.class, version.modelId(), version.version(), version.datasetVersionId(),
                version.framework(), version.quantization(), version.artifactUri(), version.artifactSha256(),
                version.sizeKb(), writeJson(version.inputSchema()), writeJson(version.outputSchema()),
                writeJson(version.hyperparameters()), version.targetHardware(), version.minFirmwareVersion());
        return getById(id);
    }

    /** Chỉ sửa mô tả kỹ thuật khi phiên bản còn ở TRAINED; trạng thái do hàm/trigger DB quản lý. */
    @Override
    public ModelVersion update(ModelVersion version) {
        jdbcTemplate.update("""
                UPDATE ml.model_versions
                SET target_hardware = ?, min_firmware_version = ?, hyperparameters = ?::jsonb
                WHERE model_version_id = ? AND status = 'TRAINED'
                """, version.targetHardware(), version.minFirmwareVersion(), writeJson(version.hyperparameters()),
                version.modelVersionId());
        return getById(version.modelVersionId());
    }

    @Override
    public void delete(UUID modelVersionId) {
        jdbcTemplate.update("DELETE FROM ml.model_versions WHERE model_version_id = ? AND status = 'TRAINED'",
                modelVersionId);
    }
}
