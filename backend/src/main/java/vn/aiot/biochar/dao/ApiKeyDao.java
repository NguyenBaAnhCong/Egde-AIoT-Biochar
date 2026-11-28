package vn.aiot.biochar.dao;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

public interface ApiKeyDao {

    public record ApiKeyCredential(
            UUID id, String prefix, List<String> scopes, UUID ownerUserId, Timestamp expiresAt, Timestamp revokedAt) {
    }

    public record CreatedKey(
            UUID id, String label, String prefix, List<String> scopes, Timestamp expiresAt, Timestamp createdAt) {
    }

    public record ApiKeyRecord(
            UUID id, String label, String prefix, List<String> scopes,
            Timestamp expiresAt, Timestamp revokedAt, Timestamp createdAt,
            String owner, Timestamp lastUsedAt, String status) {
    }

    public record RevokedKey(UUID id, String label, Timestamp revokedAt) {
    }

    ApiKeyCredential findCredential(String hash);

    CreatedKey insert(
            UUID ownerUserId, String label, String prefix, String hash, List<String> scopes, Timestamp expiresAt);

    List<ApiKeyRecord> findAll();

    RevokedKey revoke(UUID id);
}
