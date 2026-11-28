package vn.aiot.biochar.dao;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDatasetDao implements DatasetDao {

    private static final String READINESS_SQL = """
            SELECT r.dataset_version_id, r.dataset_code, r.version_no, r.status, r.split_strategy,
                   r.records, r.valid_records, r.labeled_records, r.train, r.val, r.test,
                   r.min_valid_observations, r.meets_min_observations, r.leaking_groups,
                   v.dataset_id, v.time_from, v.time_to, v.aggregation, v.split_ratio::text AS split_ratio,
                   v.random_seed, v.record_count, v.valid_count, v.labeled_count, v.checksum,
                   v.created_at, v.frozen_at, v.notes
            FROM dataset.v_version_readiness r
            JOIN dataset.dataset_versions v USING (dataset_version_id)
            """;
    private static final String RECORD_COLUMNS = """
            r.record_id, r.dataset_version_id, r.observed_at, r.site_id, r.plot_id, p.plot_code,
            r.treatment_id, r.soil_type, r.biochar_dose_kg_m2, r.crop_season_id, r.growth_stage_id,
            r.ph, r.ec, r.soil_moisture, r.soil_temperature, r.n, r.p, r.k,
            r.sensor_payload::text AS sensor_payload, r.lab_payload::text AS lab_payload,
            r.label_id, l.label_code, l.name_vi AS label_name, r.label_source, r.split,
            r.group_key, r.valid_flag, r.invalid_reason
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcDatasetDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Long countDatasets(String query, String purpose) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FROM dataset.datasets d
                WHERE (?::varchar IS NULL OR d.dataset_code ILIKE '%' || ? || '%'
                       OR d.name ILIKE '%' || ? || '%')
                  AND (?::varchar IS NULL OR d.purpose = ?)
                """, Long.class, query, query, query, purpose, purpose);
    }

    @Override
    public List<Map<String, Object>> datasets(String query, String purpose, int limit, long offset) {
        return jdbcTemplate.queryForList("""
                WITH latest AS (
                    SELECT DISTINCT ON (dataset_id) dataset_id, dataset_version_id, version_no,
                           status, record_count, valid_count, labeled_count, frozen_at
                    FROM dataset.dataset_versions
                    ORDER BY dataset_id, version_no DESC
                )
                SELECT d.dataset_id, d.dataset_code, d.name, d.purpose, d.site_id, d.experiment_id,
                       d.owner_id, d.min_valid_observations, d.description, d.created_at,
                       v.dataset_version_id AS latest_version_id, v.version_no AS latest_version_no,
                       v.status AS latest_status, v.record_count, v.valid_count, v.labeled_count, v.frozen_at
                FROM dataset.datasets d
                LEFT JOIN latest v USING (dataset_id)
                WHERE (?::varchar IS NULL OR d.dataset_code ILIKE '%' || ? || '%'
                       OR d.name ILIKE '%' || ? || '%')
                  AND (?::varchar IS NULL OR d.purpose = ?)
                ORDER BY d.created_at DESC, d.dataset_code
                LIMIT ? OFFSET ?
                """, query, query, query, purpose, purpose, limit, offset);
    }

    @Override
    public List<Map<String, Object>> dataset(UUID datasetId) {
        return jdbcTemplate.queryForList("""
                SELECT dataset_id, dataset_code, name, purpose, site_id, experiment_id,
                       owner_id, min_valid_observations, description, created_at
                FROM dataset.datasets
                WHERE dataset_id = ?
                """, datasetId);
    }

    @Override
    public Map<String, Object> createDataset(
            String code, String name, String purpose, UUID siteId, UUID experimentId,
            UUID actorId, int minimum, String description) {
        return jdbcTemplate.queryForMap("""
                INSERT INTO dataset.datasets
                    (dataset_code, name, purpose, site_id, experiment_id, owner_id,
                     min_valid_observations, description)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING dataset_id, dataset_code, name, purpose, site_id, experiment_id,
                          owner_id, min_valid_observations, description, created_at
                """,
                code, name, purpose, siteId, experimentId, actorId, minimum, description);
    }

    @Override
    public List<Map<String, Object>> versions(UUID datasetId) {
        return jdbcTemplate.queryForList(READINESS_SQL + """
                WHERE v.dataset_id = ?
                ORDER BY v.version_no DESC
                """, datasetId);
    }

    @Override
    public List<Map<String, Object>> lockDataset(UUID datasetId) {
        return jdbcTemplate.queryForList("""
                SELECT dataset_id FROM dataset.datasets WHERE dataset_id = ? FOR UPDATE
                """, datasetId);
    }

    @Override
    public Integer nextVersion(UUID datasetId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(max(version_no), 0) + 1
                FROM dataset.dataset_versions WHERE dataset_id = ?
                """, Integer.class, datasetId);
    }

    @Override
    public Map<String, Object> createVersion(
            UUID datasetId, Integer nextVersion, OffsetDateTime from, OffsetDateTime to,
            String aggregation, String splitStrategy, String ratioJson, int seed,
            UUID actorId, String notes) {
        return jdbcTemplate.queryForMap("""
                INSERT INTO dataset.dataset_versions
                    (dataset_id, version_no, time_from, time_to, aggregation,
                     split_strategy, split_ratio, random_seed, created_by, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?)
                RETURNING dataset_version_id, dataset_id, version_no, status,
                          time_from, time_to, aggregation, split_strategy,
                          split_ratio::text AS split_ratio, random_seed, created_by,
                          created_at, notes
                """,
                datasetId, nextVersion, from, to, aggregation, splitStrategy,
                ratioJson, seed, actorId, notes);
    }

    @Override
    public List<Map<String, Object>> readiness(UUID versionId) {
        return jdbcTemplate.queryForList(READINESS_SQL + " WHERE r.dataset_version_id = ?", versionId);
    }

    @Override
    public Integer buildVersion(UUID versionId) {
        return jdbcTemplate.queryForObject(
                "SELECT dataset.build_version(?)", Integer.class, versionId);
    }

    @Override
    public String freezeVersion(UUID versionId) {
        return jdbcTemplate.queryForObject(
                "SELECT dataset.freeze_version(?)", String.class, versionId);
    }

    @Override
    public List<Map<String, Object>> labels() {
        return jdbcTemplate.queryForList("""
                SELECT label_id, label_set, label_code, name_vi, class_order, description
                FROM dataset.labels
                WHERE label_set = 'SOIL_HEALTH'
                ORDER BY class_order, label_code
                """);
    }

    @Override
    public List<Map<String, Object>> distribution(UUID versionId) {
        return jdbcTemplate.queryForList("""
                SELECT l.label_code, l.name_vi, r.split, r.label_source, count(*)::int AS count
                FROM dataset.dataset_records r
                JOIN dataset.labels l USING (label_id)
                WHERE r.dataset_version_id = ?
                GROUP BY l.label_code, l.name_vi, l.class_order, r.split, r.label_source
                ORDER BY l.class_order, r.split, r.label_source
                """, versionId);
    }

    @Override
    public Long countRecords(UUID versionId, String split, Boolean valid, Boolean labeled) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FROM dataset.dataset_records r
                WHERE r.dataset_version_id = ?
                  AND (?::varchar IS NULL OR r.split = ?)
                  AND (?::boolean IS NULL OR r.valid_flag = ?)
                  AND (?::boolean IS NULL OR (r.label_id IS NOT NULL) = ?)
                """, Long.class, versionId, split, split, valid, valid, labeled, labeled);
    }

    @Override
    public List<Map<String, Object>> records(
            UUID versionId, String split, Boolean valid, Boolean labeled, int limit, long offset) {
        return jdbcTemplate.queryForList("""
                SELECT %s
                FROM dataset.dataset_records r
                LEFT JOIN dataset.labels l ON l.label_id = r.label_id
                LEFT JOIN farm.plots p ON p.plot_id = r.plot_id
                WHERE r.dataset_version_id = ?
                  AND (?::varchar IS NULL OR r.split = ?)
                  AND (?::boolean IS NULL OR r.valid_flag = ?)
                  AND (?::boolean IS NULL OR (r.label_id IS NOT NULL) = ?)
                ORDER BY r.observed_at DESC, r.record_id
                LIMIT ? OFFSET ?
                """.formatted(RECORD_COLUMNS),
                versionId, split, split, valid, valid, labeled, labeled, limit, offset);
    }

    @Override
    public List<Map<String, Object>> label(UUID labelId) {
        return jdbcTemplate.queryForList("""
                SELECT label_id, label_code FROM dataset.labels WHERE label_id = ?
                """, labelId);
    }

    @Override
    public List<Map<String, Object>> record(UUID versionId, UUID recordId) {
        return jdbcTemplate.queryForList("""
                SELECT %s
                FROM dataset.dataset_records r
                LEFT JOIN dataset.labels l ON l.label_id = r.label_id
                LEFT JOIN farm.plots p ON p.plot_id = r.plot_id
                WHERE r.dataset_version_id = ? AND r.record_id = ?
                """.formatted(RECORD_COLUMNS), versionId, recordId);
    }

    @Override
    public int assignLabel(UUID labelId, String labelSource, UUID versionId, UUID recordId) {
        return jdbcTemplate.update("""
                UPDATE dataset.dataset_records
                SET label_id = ?, label_source = ?
                WHERE dataset_version_id = ? AND record_id = ?
                """, labelId, labelSource, versionId, recordId);
    }

    @Override
    public void refreshLabeledCount(UUID versionId) {
        jdbcTemplate.update("""
                UPDATE dataset.dataset_versions
                SET labeled_count = (
                    SELECT count(*) FROM dataset.dataset_records
                    WHERE dataset_version_id = ? AND label_id IS NOT NULL)
                WHERE dataset_version_id = ?
                """, versionId, versionId);
    }

    @Override
    public void auditLabel(
            Object datasetId, UUID recordId, Object oldLabelId, Object oldLabelSource,
            UUID labelId, String labelSource, UUID actorId) {
        jdbcTemplate.update("""
                INSERT INTO data_quality.data_audit
                    (dataset_id, source_table, record_id, action, reason, old_value, new_value, actor_id, actor_type)
                VALUES (?, 'dataset.dataset_records', ?, 'UPDATE', 'Gán nhãn chuyên gia',
                        jsonb_build_object('label_id', ?, 'label_source', ?),
                        jsonb_build_object('label_id', ?, 'label_source', ?), ?, 'USER')
                """,
                datasetId, recordId.toString(), oldLabelId, oldLabelSource,
                labelId, labelSource, actorId);
    }

    @Override
    public List<Map<String, Object>> exportRecords(UUID versionId) {
        return jdbcTemplate.queryForList("""
                SELECT r.record_id, r.observed_at, r.site_id, r.plot_id, r.treatment_id,
                       r.soil_type, r.biochar_dose_kg_m2, r.crop_season_id, r.growth_stage_id,
                       r.ph, r.ec, r.soil_moisture, r.soil_temperature, r.n, r.p, r.k,
                       r.sensor_payload::text AS sensor_payload, r.lab_payload::text AS lab_payload,
                       r.label_id, r.label_source, r.split
                FROM dataset.dataset_records r
                WHERE r.dataset_version_id = ? AND r.valid_flag = true
                ORDER BY r.observed_at, r.record_id
                """, versionId);
    }
}
