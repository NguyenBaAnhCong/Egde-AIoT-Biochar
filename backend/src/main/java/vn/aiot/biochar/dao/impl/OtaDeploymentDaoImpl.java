package vn.aiot.biochar.dao.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IOtaDeploymentDao;
import vn.aiot.biochar.entity.DeploymentEvent;
import vn.aiot.biochar.entity.OtaAgentTask;
import vn.aiot.biochar.entity.OtaDeployment;
import vn.aiot.biochar.wrapper.DeploymentProgress;

@Repository
public class OtaDeploymentDaoImpl extends AbstractJdbcDao<UUID, OtaDeployment> implements IOtaDeploymentDao {

    private static final String SELECT = """
            SELECT d.deployment_id, d.package_id, p.package_code, p.package_type, p.version AS package_version,
                   p.artifact_uri, p.sha256, p.size_bytes, p.compatible_hardware, p.min_firmware_version,
                   p.model_version_id, d.gateway_id, g.gateway_code, g.hardware_model, g.firmware_version,
                   d.node_id, n.node_code, n.mcu_model, n.firmware_version AS node_firmware_version,
                   d.previous_package_id, d.attempt_no, d.status, d.progress_pct, d.integrity_ok,
                   d.compatibility_ok, d.started_at, d.finished_at, d.duration_s, d.error_message,
                   d.initiated_by, d.created_at,
                   (SELECT r.success FROM ota.rollback_events r
                      WHERE r.deployment_id = d.deployment_id
                      ORDER BY r.triggered_at DESC, r.rollback_id DESC LIMIT 1) AS rollback_success
            FROM ota.ota_deployments d
            JOIN ota.ota_packages p ON p.package_id = d.package_id
            JOIN iot.gateways g ON g.gateway_id = d.gateway_id
            LEFT JOIN iot.sensor_nodes n ON n.node_id = d.node_id""";

    private static final String NEXT_TASK = """
            SELECT d.deployment_id, d.status, d.progress_pct, d.gateway_id, g.gateway_code,
                   g.hardware_model, g.firmware_version, d.node_id, n.mcu_model,
                   n.firmware_version AS node_firmware_version,
                   p.package_id, p.package_code, p.package_type, p.model_version_id,
                   p.version, p.artifact_uri, p.sha256, p.size_bytes, p.compatible_hardware,
                   p.min_firmware_version, prev.package_id AS previous_package_id,
                   prev.package_code AS previous_package_code,
                   prev.package_type AS previous_package_type,
                   prev.model_version_id AS previous_model_version_id,
                   prev.version AS previous_version, prev.artifact_uri AS previous_artifact_uri,
                   prev.sha256 AS previous_sha256, prev.size_bytes AS previous_size_bytes,
                   prev.compatible_hardware AS previous_compatible_hardware,
                   prev.min_firmware_version AS previous_min_firmware_version
            FROM ota.ota_deployments d
            JOIN ota.ota_packages p ON p.package_id = d.package_id
            JOIN iot.gateways g ON g.gateway_id = d.gateway_id
            LEFT JOIN iot.sensor_nodes n ON n.node_id = d.node_id
            LEFT JOIN ota.ota_packages prev ON prev.package_id = d.previous_package_id
            WHERE g.gateway_code = ?
              AND (
                (d.status IN ('PENDING','DOWNLOADING','VERIFY') AND p.status = 'RELEASED')
                OR (d.status = 'ROLLBACK' AND prev.status = 'RELEASED' AND EXISTS (
                    SELECT 1 FROM ota.rollback_events r
                    WHERE r.deployment_id = d.deployment_id AND r.success IS NULL
                ))
              )
            ORDER BY d.created_at, d.deployment_id
            LIMIT 1
            """;

    public OtaDeploymentDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        super(jdbcTemplate, jsonMapper);
    }

    @Override
    protected String selectSql() {
        return SELECT;
    }

    @Override
    protected String idColumn() {
        return "d.deployment_id";
    }

    @Override
    protected Map<String, String> sortColumns() {
        return Map.of("created_at", "d.created_at", "status", "d.status",
                "gateway_code", "g.gateway_code", "finished_at", "d.finished_at");
    }

    @Override
    protected String defaultOrder() {
        return "d.created_at DESC";
    }

    @Override
    protected List<String> searchColumns() {
        return List.of("g.gateway_code", "p.package_code", "d.status");
    }

    @Override
    protected RowMapper<OtaDeployment> rowMapper() {
        return (rs, rowNum) -> new OtaDeployment(uuid(rs, "deployment_id"), uuid(rs, "package_id"),
                rs.getString("package_code"), rs.getString("package_type"), rs.getString("package_version"),
                rs.getString("artifact_uri"), rs.getString("sha256"), longValue(rs, "size_bytes"),
                strings(rs, "compatible_hardware"), rs.getString("min_firmware_version"),
                uuid(rs, "model_version_id"), uuid(rs, "gateway_id"), rs.getString("gateway_code"),
                rs.getString("hardware_model"), rs.getString("firmware_version"), uuid(rs, "node_id"),
                rs.getString("node_code"), rs.getString("mcu_model"), rs.getString("node_firmware_version"),
                uuid(rs, "previous_package_id"), intValue(rs, "attempt_no"), rs.getString("status"),
                rs.getBigDecimal("progress_pct"), bool(rs, "integrity_ok"), bool(rs, "compatibility_ok"),
                time(rs, "started_at"), time(rs, "finished_at"), rs.getBigDecimal("duration_s"),
                rs.getString("error_message"), uuid(rs, "initiated_by"), time(rs, "created_at"),
                bool(rs, "rollback_success"));
    }

    @Override
    public Optional<OtaDeployment> findById(UUID deploymentId) {
        return Optional.ofNullable(getById(deploymentId));
    }

    @Override
    public List<OtaDeployment> find(String status, String gatewayCode, int limit) {
        StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
        List<Object> arguments = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append(" AND d.status = ?");
            arguments.add(status);
        }
        if (gatewayCode != null && !gatewayCode.isBlank()) {
            sql.append(" AND g.gateway_code = ?");
            arguments.add(gatewayCode);
        }
        sql.append(" ORDER BY ").append(defaultOrder()).append(" LIMIT ?");
        arguments.add(limit);
        return jdbcTemplate.query(sql.toString(), rowMapper(), arguments.toArray());
    }

    @Override
    public Optional<String> lockStatus(UUID deploymentId) {
        return jdbcTemplate.query("SELECT status FROM ota.ota_deployments WHERE deployment_id = ? FOR UPDATE",
                (rs, rowNum) -> rs.getString(1), deploymentId).stream().findFirst();
    }

    @Override
    public List<DeploymentEvent> getEvents(UUID deploymentId) {
        return jdbcTemplate.query("""
                SELECT event_id, deployment_id, from_status, to_status, progress_pct, message, occurred_at
                FROM ota.deployment_events
                WHERE deployment_id = ?
                ORDER BY occurred_at, event_id
                """, (rs, rowNum) -> new DeploymentEvent(longValue(rs, "event_id"), uuid(rs, "deployment_id"),
                rs.getString("from_status"), rs.getString("to_status"), rs.getBigDecimal("progress_pct"),
                rs.getString("message"), time(rs, "occurred_at")), deploymentId);
    }

    @Override
    public boolean hasRunningDeployment(String gatewayCode, UUID nodeId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM ota.ota_deployments d
                JOIN iot.gateways g ON g.gateway_id = d.gateway_id
                WHERE g.gateway_code = ?
                  AND d.node_id IS NOT DISTINCT FROM CAST(? AS uuid)
                  AND d.status IN ('PENDING', 'DOWNLOADING', 'VERIFY')
                """, Long.class, gatewayCode, nodeId);
        return count != null && count > 0;
    }

    @Override
    public Optional<UUID> createFor(UUID packageId, String gatewayCode, UUID nodeId, UUID actorId) {
        String sql = """
                INSERT INTO ota.ota_deployments (
                    package_id, gateway_id, node_id, previous_package_id, initiated_by
                )
                SELECT ?, g.gateway_id, ?, (
                    SELECT old.package_id
                    FROM ota.ota_deployments old
                    JOIN ota.ota_packages old_package USING (package_id)
                    WHERE old.gateway_id = g.gateway_id
                      AND old.node_id IS NOT DISTINCT FROM ?
                      AND old.status = 'ACTIVE'
                      AND old_package.package_type = p.package_type
                    ORDER BY old.finished_at DESC NULLS LAST, old.created_at DESC
                    LIMIT 1
                ), ?
                FROM iot.gateways g
                JOIN ota.ota_packages p ON p.package_id = ?
                WHERE g.gateway_code = ? AND p.status = 'RELEASED'
                RETURNING deployment_id
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> rs.getObject(1, UUID.class),
                packageId, nodeId, nodeId, actorId, packageId, gatewayCode).stream().findFirst();
    }

    @Override
    public int updateProgress(UUID deploymentId, DeploymentProgress progress) {
        return jdbcTemplate.update("""
                UPDATE ota.ota_deployments
                SET status = ?, progress_pct = ?, integrity_ok = COALESCE(?, integrity_ok),
                    compatibility_ok = COALESCE(?, compatibility_ok), error_message = ?
                WHERE deployment_id = ?
                """, progress.status(), progress.progressPct(), progress.integrityOk(),
                progress.compatibilityOk(), progress.message(), deploymentId);
    }

    /**
     * Ghi kết quả rollback mới nhất. {@code success = null} đưa rollback về trạng thái chờ gateway xác nhận.
     * Tham số cuối phải ép kiểu: PostgreSQL không suy ra được kiểu của "? IS NULL" khi giá trị là NULL
     * và báo lỗi "could not determine data type of parameter" (từng làm API rollback trả HTTP 500).
     */
    @Override
    public int setRollbackResult(UUID deploymentId, Boolean success, String message) {
        return jdbcTemplate.update("""
                UPDATE ota.rollback_events
                SET success = ?, reason = COALESCE(?, reason)
                WHERE rollback_id = (
                    SELECT rollback_id
                    FROM ota.rollback_events
                    WHERE deployment_id = ?
                    ORDER BY triggered_at DESC, rollback_id DESC
                    LIMIT 1
                )
                  AND (success IS NULL OR CAST(? AS boolean) IS NULL)
                """, success, message, deploymentId, success);
    }

    @Override
    public Optional<OtaAgentTask> nextPending(String gatewayCode) {
        return jdbcTemplate.query(NEXT_TASK, (rs, rowNum) -> new OtaAgentTask(uuid(rs, "deployment_id"),
                rs.getString("status"), rs.getBigDecimal("progress_pct"), uuid(rs, "gateway_id"),
                rs.getString("gateway_code"), rs.getString("hardware_model"), rs.getString("firmware_version"),
                uuid(rs, "node_id"), rs.getString("mcu_model"), rs.getString("node_firmware_version"),
                uuid(rs, "package_id"), rs.getString("package_code"), rs.getString("package_type"),
                uuid(rs, "model_version_id"), rs.getString("version"), rs.getString("artifact_uri"),
                rs.getString("sha256"), longValue(rs, "size_bytes"), strings(rs, "compatible_hardware"),
                rs.getString("min_firmware_version"), uuid(rs, "previous_package_id"),
                rs.getString("previous_package_code"), rs.getString("previous_package_type"),
                uuid(rs, "previous_model_version_id"), rs.getString("previous_version"),
                rs.getString("previous_artifact_uri"), rs.getString("previous_sha256"),
                longValue(rs, "previous_size_bytes"), strings(rs, "previous_compatible_hardware"),
                rs.getString("previous_min_firmware_version")), gatewayCode).stream().findFirst();
    }

    /** Đợt OTA được tạo qua {@link #createFor}; phương thức generic này nhận entity đã có package/gateway. */
    @Override
    public OtaDeployment create(OtaDeployment deployment) {
        return createFor(deployment.packageId(), deployment.gatewayCode(), deployment.nodeId(),
                deployment.initiatedBy()).map(this::getById).orElse(null);
    }

    @Override
    public OtaDeployment update(OtaDeployment deployment) {
        updateProgress(deployment.deploymentId(), new DeploymentProgress(deployment.status(),
                deployment.progressPct(), deployment.integrityOk(), deployment.compatibilityOk(),
                deployment.errorMessage()));
        return getById(deployment.deploymentId());
    }

    /** Lịch sử OTA là dữ liệu kiểm toán nên không cho xoá. */
    @Override
    public void delete(UUID deploymentId) {
        throw new UnsupportedOperationException("Không được xoá lịch sử triển khai OTA.");
    }
}
