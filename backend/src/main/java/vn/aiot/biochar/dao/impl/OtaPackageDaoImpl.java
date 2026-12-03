package vn.aiot.biochar.dao.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IOtaPackageDao;
import vn.aiot.biochar.entity.OtaKpi;
import vn.aiot.biochar.entity.OtaPackage;

@Repository
public class OtaPackageDaoImpl extends AbstractJdbcDao<UUID, OtaPackage> implements IOtaPackageDao {

    private static final String SELECT = """
            SELECT p.package_id, p.package_code, p.package_type, p.model_version_id,
                   m.model_code, v.version AS model_version, v.status AS model_version_status,
                   v.artifact_sha256 AS model_artifact_sha256,
                   p.version, p.artifact_uri, p.sha256, p.signature, p.size_bytes, p.compatible_hardware,
                   p.min_firmware_version, p.release_notes, p.status, p.created_by, p.created_at
            FROM ota.ota_packages p
            LEFT JOIN ml.model_versions v ON v.model_version_id = p.model_version_id
            LEFT JOIN ml.models m ON m.model_id = v.model_id""";

    public OtaPackageDaoImpl(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        super(jdbcTemplate, jsonMapper);
    }

    @Override
    protected String selectSql() {
        return SELECT;
    }

    @Override
    protected String idColumn() {
        return "p.package_id";
    }

    @Override
    protected Map<String, String> sortColumns() {
        return Map.of("package_code", "p.package_code", "package_type", "p.package_type",
                "status", "p.status", "created_at", "p.created_at");
    }

    @Override
    protected String defaultOrder() {
        return "p.created_at DESC, p.package_code";
    }

    @Override
    protected List<String> searchColumns() {
        return List.of("p.package_code", "p.version", "m.model_code");
    }

    @Override
    protected RowMapper<OtaPackage> rowMapper() {
        return (rs, rowNum) -> new OtaPackage(uuid(rs, "package_id"), rs.getString("package_code"),
                rs.getString("package_type"), uuid(rs, "model_version_id"), rs.getString("model_code"),
                rs.getString("model_version"), rs.getString("model_version_status"),
                rs.getString("model_artifact_sha256"), rs.getString("version"), rs.getString("artifact_uri"),
                rs.getString("sha256"), rs.getString("signature"), longValue(rs, "size_bytes"),
                strings(rs, "compatible_hardware"), rs.getString("min_firmware_version"),
                rs.getString("release_notes"), rs.getString("status"), uuid(rs, "created_by"),
                time(rs, "created_at"));
    }

    @Override
    public Optional<OtaPackage> findById(UUID packageId) {
        return Optional.ofNullable(getById(packageId));
    }

    @Override
    public Optional<String> lockStatus(UUID packageId) {
        return jdbcTemplate.query("SELECT status FROM ota.ota_packages WHERE package_id = ? FOR UPDATE",
                (rs, rowNum) -> rs.getString(1), packageId).stream().findFirst();
    }

    @Override
    public int updateStatus(UUID packageId, String expectedStatus, String status) {
        return jdbcTemplate.update("UPDATE ota.ota_packages SET status = ? WHERE package_id = ? AND status = ?",
                status, packageId, expectedStatus);
    }

    @Override
    public long countRunningOrActiveDeployments(UUID packageId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM ota.ota_deployments
                WHERE package_id = ? AND status IN ('PENDING','DOWNLOADING','VERIFY','ACTIVE')
                """, Long.class, packageId);
        return count == null ? 0 : count;
    }

    @Override
    public List<OtaKpi> getKpis() {
        return jdbcTemplate.query("""
                SELECT package_type, finished, succeeded, success_rate_pct,
                       avg_duration_min, max_duration_min, over_10_min
                FROM ota.v_ota_kpi
                ORDER BY package_type
                """, (rs, rowNum) -> new OtaKpi(rs.getString("package_type"), longValue(rs, "finished"),
                longValue(rs, "succeeded"), rs.getBigDecimal("success_rate_pct"),
                rs.getBigDecimal("avg_duration_min"), rs.getBigDecimal("max_duration_min"),
                longValue(rs, "over_10_min")));
    }

    @Override
    public OtaPackage create(OtaPackage otaPackage) {
        List<String> hardware = otaPackage.compatibleHardware() == null ? List.of() : otaPackage.compatibleHardware();
        String arrayExpression = hardware.isEmpty()
                ? "ARRAY[]::varchar[]"
                : "ARRAY[" + String.join(", ", Collections.nCopies(hardware.size(), "?")) + "]::varchar[]";
        String sql = """
                INSERT INTO ota.ota_packages (
                    package_code, package_type, model_version_id, version, artifact_uri, sha256,
                    signature, size_bytes, compatible_hardware, min_firmware_version, release_notes, created_by
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ARRAY_EXPR, ?, ?, ?)
                RETURNING package_id
                """.replace("ARRAY_EXPR", arrayExpression);
        List<Object> arguments = new ArrayList<>();
        arguments.add(otaPackage.packageCode());
        arguments.add(otaPackage.packageType());
        arguments.add(otaPackage.modelVersionId());
        arguments.add(otaPackage.version());
        arguments.add(otaPackage.artifactUri());
        arguments.add(otaPackage.sha256());
        arguments.add(otaPackage.signature());
        arguments.add(otaPackage.sizeBytes());
        arguments.addAll(hardware);
        arguments.add(otaPackage.minFirmwareVersion());
        arguments.add(otaPackage.releaseNotes());
        arguments.add(otaPackage.createdBy());
        UUID id = jdbcTemplate.queryForObject(sql, UUID.class, arguments.toArray());
        return getById(id);
    }

    /** Chỉ sửa ghi chú phát hành khi gói còn DRAFT; artifact đã ký không được thay đổi. */
    @Override
    public OtaPackage update(OtaPackage otaPackage) {
        jdbcTemplate.update("UPDATE ota.ota_packages SET release_notes = ? WHERE package_id = ? AND status = 'DRAFT'",
                otaPackage.releaseNotes(), otaPackage.packageId());
        return getById(otaPackage.packageId());
    }

    @Override
    public void delete(UUID packageId) {
        jdbcTemplate.update("DELETE FROM ota.ota_packages WHERE package_id = ? AND status = 'DRAFT'", packageId);
    }
}
