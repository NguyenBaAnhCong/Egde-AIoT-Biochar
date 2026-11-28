package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

public record AuditSummary(
        @JsonProperty("window_hours") int windowHours,
        @JsonProperty("changes_by_operation") Map<String, Integer> changesByOperation,
        int logins,
        @JsonProperty("failed_logins") int failedLogins,
        @JsonProperty("denied_calls") int deniedCalls) {
}
