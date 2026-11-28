package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSystemDao implements SystemDao {

    private static final String SCHEMAS = """
            ('ref','iam','farm','experiment','biochar','iot','calibration','laboratory',
             'data_quality','dataset','sqi','ml','ota','alert','reporting','audit')
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcSystemDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Map<String, Object> databaseInfo() {
        return jdbcTemplate.queryForMap("""
                SELECT current_database() AS name, version() AS version,
                       pg_database_size(current_database())::bigint AS size_bytes,
                       now() AS server_time,
                       (SELECT count(*)::int FROM information_schema.schemata
                         WHERE schema_name IN
                """ + SCHEMAS + ") AS domain_schemas");
    }

    @Override
    public Map<String, Object> counts() {
        return jdbcTemplate.queryForMap("""
                SELECT (SELECT count(*)::int FROM iam.users) AS users,
                       (SELECT count(*)::int FROM iam.users WHERE is_active) AS active_users,
                       (SELECT count(*)::int FROM iam.api_keys
                         WHERE revoked_at IS NULL AND (expires_at IS NULL OR expires_at > now())) AS active_api_keys,
                       (SELECT count(*)::int FROM audit.audit_logs
                         WHERE occurred_at > now() - interval '24 hours') AS changes_24h,
                       (SELECT count(*)::int FROM audit.access_logs
                         WHERE action = 'LOGIN_FAILED'
                           AND occurred_at > now() - interval '24 hours') AS failed_logins_24h
                """);
    }

    @Override
    public List<MigrationRecord> migrations() {
        return jdbcTemplate.query("""
                SELECT filename, applied_at
                  FROM public.schema_migrations
                 ORDER BY filename
                """, (rs, row) -> new MigrationRecord(rs.getString("filename"), rs.getTimestamp("applied_at")));
    }

    @Override
    public boolean migrationTableExists() {
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT to_regclass('public.schema_migrations') IS NOT NULL", Boolean.class);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public Map<String, Object> health() {
        return jdbcTemplate.queryForMap("""
                SELECT now() AS server_time,
                       current_database() AS db,
                       (SELECT count(*)::int
                          FROM information_schema.schemata
                          WHERE schema_name IN (
                              'ref', 'iam', 'farm', 'experiment', 'biochar', 'iot', 'calibration', 'laboratory',
                              'data_quality', 'dataset', 'sqi', 'ml', 'ota', 'alert', 'reporting', 'audit'
                          )) AS domain_schemas
                """);
    }


}
