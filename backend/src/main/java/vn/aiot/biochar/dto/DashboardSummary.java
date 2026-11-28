package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record DashboardSummary(
        @JsonProperty("generated_at") Instant generatedAt,
        DashboardAcceptance acceptance,
        List<Map<String, Object>> plots,
        @JsonProperty("open_alerts") int openAlerts) {
}
