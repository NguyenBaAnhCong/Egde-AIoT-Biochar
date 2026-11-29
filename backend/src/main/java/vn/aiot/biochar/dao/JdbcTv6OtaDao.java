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
public class JdbcTv6OtaDao implements Tv6OtaDao {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public JdbcTv6OtaDao(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public List<Map<String, Object>> packages() {
        return jdbcTemplate.queryForList("""
                SELECT p.package_id, p.package_code, p.package_type, p.model_version_id,
                       m.model_code, v.version AS model_version, p.version, p.artifact_uri, p.sha256,
                       p.signature, p.size_bytes, array_to_json(p.compatible_hardware)::text AS hardware_json,
                       p.min_firmware_version, p.release_notes, p.status, p.created_by, p.created_at
                FROM ota.ota_packages p
                LEFT JOIN ml.model_versions v USING (model_version_id)
                LEFT JOIN ml.models m USING (model_id)
                ORDER BY p.created_at DESC, p.package_code
                """).stream().map(this::decodeHardware).toList();
    }

    @Override
    public List<Map<String, Object>> kpis() {
        return jdbcTemplate.queryForList("""
                SELECT package_type, finished, succeeded, success_rate_pct,
                       avg_duration_min, max_duration_min, over_10_min
                FROM ota.v_ota_kpi
                ORDER BY package_type
                """);
    }

    @Override
    public Optional<Map<String, Object>> packageById(UUID packageId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT p.package_id, p.package_code, p.package_type, p.model_version_id,
                       m.model_code, v.version AS model_version, v.status AS model_version_status,
                       v.artifact_sha256 AS model_artifact_sha256,
                       p.version, p.artifact_uri, p.sha256, p.signature, p.size_bytes,
                       array_to_json(p.compatible_hardware)::text AS hardware_json,
                       p.min_firmware_version, p.release_notes, p.status, p.created_by, p.created_at
                FROM ota.ota_packages p
                LEFT JOIN ml.model_versions v USING (model_version_id)
                LEFT JOIN ml.models m USING (model_id)
                WHERE p.package_id = ?
                """, packageId);
        return rows.stream().map(this::decodeHardware).findFirst();
    }

    @Override
    public Optional<String> lockPackageStatus(UUID packageId) {
        List<String> rows = jdbcTemplate.query(
                "SELECT status FROM ota.ota_packages WHERE package_id = ? FOR UPDATE",
                (resultSet, rowNum) -> resultSet.getString(1),
                packageId);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<Map<String, Object>> gateway(String gatewayCode) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT gateway_id, gateway_code, hardware_model, firmware_version, current_model_version_id, status
                FROM iot.gateways
                WHERE gateway_code = ?
                """, gatewayCode);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<Map<String, Object>> node(UUID nodeId, UUID gatewayId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT node_id, gateway_id, node_code, mcu_model AS hardware_model, firmware_version, status
                FROM iot.sensor_nodes
                WHERE node_id = ? AND gateway_id = ?
                """, nodeId, gatewayId);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<Map<String, Object>> modelVersion(UUID modelVersionId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT model_version_id, version, status, artifact_sha256
                FROM ml.model_versions
                WHERE model_version_id = ?
                """, modelVersionId);
        return rows.stream().findFirst();
    }

    @Override
    public UUID createPackage(PackageInput input, UUID actorId) {
        String arrayExpression = input.compatibleHardware().isEmpty()
                ? "ARRAY[]::varchar[]"
                : "ARRAY[" + String.join(", ", java.util.Collections.nCopies(
                        input.compatibleHardware().size(), "?")) + "]::varchar[]";
        String sql = """
                INSERT INTO ota.ota_packages (
                    package_code, package_type, model_version_id, version, artifact_uri, sha256,
                    signature, size_bytes, compatible_hardware, min_firmware_version, release_notes, created_by
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ARRAY_EXPR, ?, ?, ?)
                RETURNING package_id
                """.replace("ARRAY_EXPR", arrayExpression);
        List<Object> arguments = new ArrayList<>();
        arguments.add(input.packageCode());
        arguments.add(input.packageType());
        arguments.add(input.modelVersionId());
        arguments.add(input.version());
        arguments.add(input.artifactUri());
        arguments.add(input.sha256());
        arguments.add(input.signature());
        arguments.add(input.sizeBytes());
        arguments.addAll(input.compatibleHardware());
        arguments.add(input.minFirmwareVersion());
        arguments.add(input.releaseNotes());
        arguments.add(actorId);
        return jdbcTemplate.queryForObject(sql, UUID.class, arguments.toArray());
    }

    @Override
    public int updatePackageStatus(UUID packageId, String expectedStatus, String status) {
        return jdbcTemplate.update(
                "UPDATE ota.ota_packages SET status = ? WHERE package_id = ? AND status = ?",
                status, packageId, expectedStatus);
    }

    @Override
    public long countDeploymentsForPackage(UUID packageId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM ota.ota_deployments
                WHERE package_id = ? AND status IN ('PENDING','DOWNLOADING','VERIFY','ACTIVE')
                """, Long.class, packageId);
        return count == null ? 0 : count;
    }

    @Override
    public List<Map<String, Object>> deployments(String status, String gatewayCode) {
        StringBuilder sql = new StringBuilder("""
                SELECT d.deployment_id, d.package_id, p.package_code, p.package_type, p.version AS package_version,
                       p.artifact_uri, p.sha256, p.size_bytes, p.model_version_id, d.gateway_id, g.gateway_code,
                       g.hardware_model, d.node_id, n.node_code, d.previous_package_id, d.attempt_no,
                       d.status, d.progress_pct, d.integrity_ok, d.compatibility_ok, d.started_at,
                       d.finished_at, d.duration_s, d.error_message, d.initiated_by, d.created_at
                FROM ota.ota_deployments d
                JOIN ota.ota_packages p USING (package_id)
                JOIN iot.gateways g USING (gateway_id)
                LEFT JOIN iot.sensor_nodes n USING (node_id)
                WHERE 1 = 1
                """);
        List<Object> arguments = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            sql.append(" AND d.status = ?");
            arguments.add(status);
        }
        if (gatewayCode != null && !gatewayCode.isBlank()) {
            sql.append(" AND g.gateway_code = ?");
            arguments.add(gatewayCode);
        }
        sql.append(" ORDER BY d.created_at DESC LIMIT 200");
        return jdbcTemplate.queryForList(sql.toString(), arguments.toArray());
    }

    @Override
    public Optional<Map<String, Object>> deployment(UUID deploymentId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT d.deployment_id, d.package_id, p.package_code, p.package_type, p.version AS package_version,
                       p.artifact_uri, p.sha256, p.size_bytes,
                       array_to_json(p.compatible_hardware)::text AS hardware_json,
                       p.min_firmware_version, p.model_version_id, d.gateway_id, g.gateway_code,
                       g.hardware_model, g.firmware_version, d.node_id, n.node_code, n.mcu_model,
                       n.firmware_version AS node_firmware_version, d.previous_package_id, d.attempt_no,
                       d.status, d.progress_pct, d.integrity_ok, d.compatibility_ok, d.started_at,
                       d.finished_at, d.duration_s, d.error_message, d.initiated_by, d.created_at,
                       (SELECT r.success FROM ota.rollback_events r
                          WHERE r.deployment_id = d.deployment_id
                          ORDER BY r.triggered_at DESC, r.rollback_id DESC LIMIT 1) AS rollback_success
                FROM ota.ota_deployments d
                JOIN ota.ota_packages p USING (package_id)
                JOIN iot.gateways g USING (gateway_id)
                LEFT JOIN iot.sensor_nodes n USING (node_id)
                WHERE d.deployment_id = ?
                """, deploymentId);
        return rows.stream().map(this::decodeHardware).findFirst();
    }

    @Override
    public Optional<String> lockDeploymentStatus(UUID deploymentId) {
        List<String> rows = jdbcTemplate.query(
                "SELECT status FROM ota.ota_deployments WHERE deployment_id = ? FOR UPDATE",
                (resultSet, rowNum) -> resultSet.getString(1),
                deploymentId);
        return rows.stream().findFirst();
    }

    @Override
    public List<Map<String, Object>> deploymentEvents(UUID deploymentId) {
        return jdbcTemplate.queryForList("""
                SELECT event_id, deployment_id, from_status, to_status, progress_pct, message, occurred_at
                FROM ota.deployment_events
                WHERE deployment_id = ?
                ORDER BY occurred_at, event_id
                """, deploymentId);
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
    public Optional<UUID> createDeployment(UUID packageId, String gatewayCode, UUID nodeId, UUID actorId) {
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
        List<UUID> rows = jdbcTemplate.query(sql,
                (resultSet, rowNum) -> resultSet.getObject(1, UUID.class),
                packageId, nodeId, nodeId, actorId, packageId, gatewayCode);
        return rows.stream().findFirst();
    }

    @Override
    public int updateDeployment(UUID deploymentId, DeploymentUpdate update) {
        return jdbcTemplate.update("""
                UPDATE ota.ota_deployments
                SET status = ?, progress_pct = ?, integrity_ok = COALESCE(?, integrity_ok),
                    compatibility_ok = COALESCE(?, compatibility_ok), error_message = ?
                WHERE deployment_id = ?
                """, update.status(), update.progressPct(), update.integrityOk(),
                update.compatibilityOk(), update.message(), deploymentId);
    }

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
                  AND (success IS NULL OR ? IS NULL)
                """, success, message, deploymentId, success);
    }

    @Override
    public Optional<Map<String, Object>> nextPendingDeployment(String gatewayCode) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT d.deployment_id, d.status, d.progress_pct, d.gateway_id, g.gateway_code,
                       g.hardware_model, g.firmware_version, d.node_id, n.mcu_model,
                       n.firmware_version AS node_firmware_version,
                       p.package_id, p.package_code, p.package_type, p.model_version_id,
                       p.version, p.artifact_uri, p.sha256, p.size_bytes,
                       array_to_json(p.compatible_hardware)::text AS hardware_json,
                       p.min_firmware_version, prev.package_id AS previous_package_id,
                       prev.package_code AS previous_package_code,
                       prev.package_type AS previous_package_type,
                       prev.model_version_id AS previous_model_version_id,
                       prev.version AS previous_version, prev.artifact_uri AS previous_artifact_uri,
                       prev.sha256 AS previous_sha256, prev.size_bytes AS previous_size_bytes,
                       array_to_json(prev.compatible_hardware)::text AS previous_hardware_json,
                       prev.min_firmware_version AS previous_min_firmware_version
                FROM ota.ota_deployments d
                JOIN ota.ota_packages p USING (package_id)
                JOIN iot.gateways g USING (gateway_id)
                LEFT JOIN iot.sensor_nodes n USING (node_id)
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
                """, gatewayCode);
        return rows.stream().map(this::decodeHardware).findFirst();
    }

    @Override
    public void restoreFirmware(String gatewayCode, UUID nodeId, String version) {
        if (nodeId == null) {
            jdbcTemplate.update("UPDATE iot.gateways SET firmware_version = ? WHERE gateway_code = ?",
                    version, gatewayCode);
        } else {
            jdbcTemplate.update("UPDATE iot.sensor_nodes SET firmware_version = ? WHERE node_id = ?",
                    version, nodeId);
        }
    }

    private Map<String, Object> decodeHardware(Map<String, Object> row) {
        Object raw = row.remove("hardware_json");
        if (raw instanceof String json && !json.isBlank()) {
            try {
                row.put("compatible_hardware", jsonMapper.readValue(json, Object.class));
            } catch (JacksonException exception) {
                throw new IllegalStateException("Không thể đọc hardware compatibility của OTA.", exception);
            }
        }
        Object previousRaw = row.remove("previous_hardware_json");
        if (previousRaw instanceof String json && !json.isBlank()) {
            try {
                row.put("previous_compatible_hardware", jsonMapper.readValue(json, Object.class));
            } catch (JacksonException exception) {
                throw new IllegalStateException("Không thể đọc hardware compatibility khi rollback OTA.", exception);
            }
        }
        return row;
    }
}
