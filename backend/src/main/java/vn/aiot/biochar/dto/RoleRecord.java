package vn.aiot.biochar.dto;

import java.util.UUID;

public record RoleRecord(UUID id, String roleCode, String name, String description) {
}
