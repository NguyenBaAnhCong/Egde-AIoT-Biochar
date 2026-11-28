package vn.aiot.biochar.dao;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcApiKeyDao implements ApiKeyDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcApiKeyDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public ApiKeyCredential findCredential(String hash) {
        List<ApiKeyCredential> rows = jdbcTemplate.query("""
                SELECT api_key_id, key_prefix, scopes, owner_user_id, expires_at, revoked_at
                  FROM iam.api_keys
                 WHERE key_hash = ?
                """, (rs, row) -> new ApiKeyCredential(
                rs.getObject("api_key_id", UUID.class),
                rs.getString("key_prefix"),
                strings(rs.getArray("scopes")),
                rs.getObject("owner_user_id", UUID.class),
                rs.getTimestamp("expires_at"),
                rs.getTimestamp("revoked_at")), hash);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public CreatedKey insert(
            UUID ownerUserId, String label, String prefix, String hash, List<String> scopes, Timestamp expiresAt) {
        return jdbcTemplate.execute((org.springframework.jdbc.core.ConnectionCallback<CreatedKey>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO iam.api_keys
                        (owner_user_id, label, key_prefix, key_hash, scopes, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    RETURNING api_key_id, label, key_prefix, scopes, expires_at, created_at
                    """)) {
                statement.setObject(1, ownerUserId);
                statement.setString(2, label);
                statement.setString(3, prefix);
                statement.setString(4, hash);
                statement.setArray(5, connection.createArrayOf("text", scopes.toArray()));
                statement.setTimestamp(6, expiresAt);
                try (var result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw new IllegalStateException("Không nhận được API key vừa tạo");
                    }
                    return new CreatedKey(
                            result.getObject("api_key_id", UUID.class),
                            result.getString("label"),
                            result.getString("key_prefix"),
                            strings(result.getArray("scopes")),
                            result.getTimestamp("expires_at"),
                            result.getTimestamp("created_at"));
                }
            }
        });
    }

    @Override
    public List<ApiKeyRecord> findAll() {
        return jdbcTemplate.query("""
                SELECT k.api_key_id, k.label, k.key_prefix, k.scopes, k.expires_at, k.revoked_at, k.created_at,
                       u.username AS owner,
                       (SELECT max(a.occurred_at)
                          FROM audit.access_logs a
                         WHERE a.api_key_id = k.api_key_id) AS last_used_at,
                       CASE WHEN k.revoked_at IS NOT NULL THEN 'REVOKED'
                            WHEN k.expires_at IS NOT NULL AND k.expires_at < now() THEN 'EXPIRED'
                            ELSE 'ACTIVE' END AS status
                  FROM iam.api_keys k
                  LEFT JOIN iam.users u ON u.user_id = k.owner_user_id
                 ORDER BY k.created_at DESC
                """, (rs, row) -> new ApiKeyRecord(
                rs.getObject("api_key_id", UUID.class),
                rs.getString("label"),
                rs.getString("key_prefix"),
                strings(rs.getArray("scopes")),
                rs.getTimestamp("expires_at"),
                rs.getTimestamp("revoked_at"),
                rs.getTimestamp("created_at"),
                rs.getString("owner"),
                rs.getTimestamp("last_used_at"),
                rs.getString("status")));
    }

    @Override
    public RevokedKey revoke(UUID id) {
        List<RevokedKey> rows = jdbcTemplate.query("""
                UPDATE iam.api_keys
                   SET revoked_at = now()
                 WHERE api_key_id = ? AND revoked_at IS NULL
                RETURNING api_key_id, label, revoked_at
                """, (rs, row) -> new RevokedKey(
                rs.getObject("api_key_id", UUID.class),
                rs.getString("label"),
                rs.getTimestamp("revoked_at")), id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private List<String> strings(Array sqlArray) throws java.sql.SQLException {
        Object[] values = (Object[]) sqlArray.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }








}
