package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;

public record RoleDetail(
        UUID id, @JsonProperty("role_code") String roleCode, String name, String description,
        List<PermissionView> permissions) {
}
