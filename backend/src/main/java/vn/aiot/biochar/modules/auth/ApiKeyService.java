package vn.aiot.biochar.modules.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.ApiKeyDao;

@Service
public class ApiKeyService {

    public static final List<String> SCOPES = List.of(
            "iot.ingest", "iot.read", "ml.inference", "ota.update");

    private final ApiKeyDao apiKeyDao;
    private final UserTransactionService userTransactionService;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApiKeyService(ApiKeyDao apiKeyDao, UserTransactionService userTransactionService) {
        this.apiKeyDao = apiKeyDao;
        this.userTransactionService = userTransactionService;
    }

    public ApiKeyPrincipal authenticate(String rawKey) {
        String hash = hashApiKey(rawKey);
        ApiKeyDao.ApiKeyCredential row = apiKeyDao.findCredential(hash);
        if (row == null || row.revokedAt() != null
                || row.expiresAt() != null && !row.expiresAt().toInstant().isAfter(Instant.now())) {
            throw AppException.unauthorized("API key không hợp lệ, đã bị thu hồi hoặc đã hết hạn");
        }
        return new ApiKeyPrincipal(row.id(), row.prefix(), row.scopes(), row.ownerUserId());
    }

    public CreatedApiKey create(UUID ownerUserId, String label, List<String> scopes, Integer expiresInDays) {
        if (scopes == null || scopes.isEmpty()) {
            throw AppException.badRequest("Chọn ít nhất một phạm vi");
        }
        List<String> normalizedScopes = scopes.stream().distinct().toList();
        List<String> unknown = normalizedScopes.stream().filter(scope -> !SCOPES.contains(scope)).toList();
        if (!unknown.isEmpty()) {
            throw AppException.badRequest("Phạm vi API key không hợp lệ");
        }

        byte[] prefixBytes = new byte[4];
        byte[] secretBytes = new byte[24];
        secureRandom.nextBytes(prefixBytes);
        secureRandom.nextBytes(secretBytes);
        String prefix = "ak_" + HexFormat.of().formatHex(prefixBytes);
        String key = prefix + "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);
        String hash = hashApiKey(key);
        Timestamp expiresAt = expiresInDays == null
                ? null
                : Timestamp.from(Instant.now().plusSeconds(expiresInDays.longValue() * 86_400));

        ApiKeyDao.CreatedKey row = userTransactionService.execute(ownerUserId, "Tạo API key", () ->
                apiKeyDao.insert(ownerUserId, label, prefix, hash, normalizedScopes, expiresAt));

        return new CreatedApiKey(
                row.id(), row.label(), row.prefix(), row.scopes(), row.expiresAt(), row.createdAt(),
                key, "Hãy lưu key này ngay. Hệ thống sẽ không hiển thị lại.");
    }

    public List<ApiKeyView> list() {
        return apiKeyDao.findAll().stream()
                .map(row -> new ApiKeyView(row.id(), row.label(), row.prefix(), row.scopes(),
                        row.expiresAt(), row.revokedAt(), row.createdAt(), row.owner(),
                        row.lastUsedAt(), row.status()))
                .toList();
    }

    public RevokedApiKey revoke(UUID actorId, UUID id) {
        ApiKeyDao.RevokedKey row = userTransactionService.execute(actorId, "Thu hồi API key", () ->
                apiKeyDao.revoke(id));
        if (row == null) {
            throw AppException.notFound("Không tìm thấy key hoặc key đã bị thu hồi");
        }
        return new RevokedApiKey(row.id(), row.label(), row.revokedAt());
    }

    public static String hashApiKey(String key) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Thiếu thuật toán SHA-256", exception);
        }
    }

    public record ApiKeyView(
            UUID id, String label, String prefix, List<String> scopes,
            Timestamp expires_at, Timestamp revoked_at, Timestamp created_at,
            String owner, Timestamp last_used_at, String status) {
    }

    public record CreatedApiKey(
            UUID id, String label, String prefix, List<String> scopes, Timestamp expires_at,
            Timestamp created_at, String key, String warning) {
    }

    public record RevokedApiKey(UUID id, String label, Timestamp revoked_at) {
    }
}
