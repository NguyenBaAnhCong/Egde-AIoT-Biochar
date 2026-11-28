package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record RoleSummary(
        UUID id, @JsonProperty("role_code") String roleCode, String name, String description,
        @JsonProperty("permission_count") int permissionCount,
        @JsonProperty("active_user_count") int activeUserCount) {
}
