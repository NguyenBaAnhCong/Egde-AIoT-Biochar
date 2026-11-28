package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PermissionView(
        @JsonProperty("permission_code") String permissionCode,
        String domain, String action, String description) {
}
