package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.sql.Timestamp;
import java.util.UUID;

public record AccessLogView(
        @JsonProperty("id") long id,
        @JsonProperty("occurred_at") Timestamp occurredAt,
        @JsonProperty("user_id") UUID userId,
        String username,
        @JsonProperty("api_key_id") UUID apiKeyId,
        @JsonProperty("api_key_prefix") String apiKeyPrefix,
        String action,
        String resource,
        @JsonProperty("http_method") String httpMethod,
        @JsonProperty("status_code") Integer statusCode,
        @JsonProperty("ip_address") String ipAddress,
        @JsonProperty("user_agent") String userAgent) {
}
