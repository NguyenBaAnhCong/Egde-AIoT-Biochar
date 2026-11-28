package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

public record UserView(
        UUID id, String username, String email,
        @JsonProperty("full_name") String fullName,
        @JsonProperty("is_active") boolean isActive,
        @JsonProperty("organization_id") UUID organizationId,
        @JsonProperty("organization_name") String organizationName,
        @JsonProperty("created_at") Timestamp createdAt,
        List<String> roles,
        @JsonProperty("last_login_at") Timestamp lastLoginAt,
        List<String> permissions) {
}
