package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.sql.Timestamp;
import java.util.UUID;

public record OrganizationView(
        UUID id, String code, String name,
        @JsonProperty("org_type") String orgType,
        @JsonProperty("created_at") Timestamp createdAt,
        @JsonProperty("user_count") int userCount) {
}
