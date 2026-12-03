package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record DeploymentEvent(
        Long eventId,
        UUID deploymentId,
        String fromStatus,
        String toStatus,
        BigDecimal progressPct,
        String message,
        OffsetDateTime occurredAt) {
}
