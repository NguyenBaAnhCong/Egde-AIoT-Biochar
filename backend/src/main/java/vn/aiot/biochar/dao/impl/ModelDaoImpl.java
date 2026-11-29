package vn.aiot.biochar.dao.impl;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IModelDao;
import vn.aiot.biochar.entity.Model;

@Repository
public class ModelDaoImpl extends AbstractJdbcDao<UUID, Model> implements IModelDao {

    private static final String SELECT = """
            SELECT m.model_id, m.model_code, m.name, m.task_type, m.target, m.algorithm,
                   m.description, m.owner_id, m.created_at,
                   (SELECT count(*) FROM ml.model_versions v WHERE v.model_id = m.model_id) AS version_count,
                   (SELECT max(v.created_at) FROM ml.model_versions v WHERE v.model_id = m.model_id)
                       AS latest_version_at
            FROM ml.models m""";

    public ModelDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        super(jdbcTemplate, jsonMapper);
    }

    @Override
    protected String selectSql() {
        return SELECT;
    }

    @Override
    protected String idColumn() {
        return "m.model_id";
    }

    @Override
    protected Map<String, String> sortColumns() {
        return Map.of("model_code", "m.model_code", "name", "m.name", "task_type", "m.task_type",
                "created_at", "m.created_at");
    }

    @Override
    protected String defaultOrder() {
        return "m.created_at DESC, m.model_code";
    }

    @Override
    protected List<String> searchColumns() {
        return List.of("m.model_code", "m.name", "m.target");
    }

    @Override
    protected RowMapper<Model> rowMapper() {
        return (rs, rowNum) -> new Model(uuid(rs, "model_id"), rs.getString("model_code"), rs.getString("name"),
                rs.getString("task_type"), rs.getString("target"), rs.getString("algorithm"),
                rs.getString("description"), uuid(rs, "owner_id"), time(rs, "created_at"),
                longValue(rs, "version_count"), time(rs, "latest_version_at"));
    }

    @Override
    public Optional<Model> findById(UUID modelId) {
        return Optional.ofNullable(getById(modelId));
    }

    @Override
    public Optional<UUID> findIdByCode(String modelCode) {
        return jdbcTemplate.query("SELECT model_id FROM ml.models WHERE model_code = ?",
                (rs, rowNum) -> uuid(rs, "model_id"), modelCode).stream().findFirst();
    }

    @Override
    public Model create(Model model) {
        UUID id = jdbcTemplate.queryForObject("""
                INSERT INTO ml.models (model_code, name, task_type, target, algorithm, description, owner_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING model_id
                """, UUID.class, model.modelCode(), model.name(), model.taskType(), model.target(),
                model.algorithm(), model.description(), model.ownerId());
        return getById(id);
    }

    @Override
    public Model update(Model model) {
        jdbcTemplate.update("""
                UPDATE ml.models SET name = ?, target = ?, algorithm = ?, description = ?
                WHERE model_id = ?
                """, model.name(), model.target(), model.algorithm(), model.description(), model.modelId());
        return getById(model.modelId());
    }

    @Override
    public void delete(UUID modelId) {
        jdbcTemplate.update("DELETE FROM ml.models WHERE model_id = ?", modelId);
    }
}
