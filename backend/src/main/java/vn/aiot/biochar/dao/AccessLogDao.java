package vn.aiot.biochar.dao;

import java.util.UUID;

public interface AccessLogDao {

    void recordLogin(
        UUID userId, String action, String resource, String ipAddress, String userAgent, int status);

    void recordApiCall(
        UUID userId, UUID apiKeyId, String action, String resource, String method, int status,
        String ipAddress, String userAgent);
}
