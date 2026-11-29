package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một sự kiện chuyển trạng thái của đợt OTA.
 */
public record DeploymentEventDto(
        @JsonProperty("event_id") Long eventId,
        @JsonProperty("deployment_id") UUID deploymentId,
        @JsonProperty("from_status") String fromStatus,
        @JsonProperty("to_status") String toStatus,
        @JsonProperty("progress_pct") BigDecimal progressPct,
        @JsonProperty("message") String message,
        @JsonProperty("occurred_at") OffsetDateTime occurredAt) {
}
