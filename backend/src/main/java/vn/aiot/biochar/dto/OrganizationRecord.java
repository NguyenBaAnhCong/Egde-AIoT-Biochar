package vn.aiot.biochar.dto;

import java.sql.Timestamp;
import java.util.UUID;

public record OrganizationRecord(
        UUID id, String code, String name, String orgType, Timestamp createdAt) {
}
