package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record AuditLogSummary(
        @JsonProperty("id") long id,
        @JsonProperty("occurred_at") Timestamp occurredAt,
        @JsonProperty("actor_id") UUID actorId,
        @JsonProperty("actor_type") String actorType,
        @JsonProperty("actor_username") String actorUsername,
        @JsonProperty("schema_name") String schemaName,
        @JsonProperty("table_name") String tableName,
        String operation,
        @JsonProperty("record_pk") JsonNode recordPk,
        @JsonProperty("changed_fields") List<String> changedFields,
        @JsonProperty("client_ip") String clientIp,
        String application) {
}
