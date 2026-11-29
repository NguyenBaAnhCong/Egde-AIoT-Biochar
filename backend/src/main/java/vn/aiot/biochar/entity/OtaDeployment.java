package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record OtaDeployment(
        UUID deploymentId,
        UUID packageId,
        String packageCode,
        String packageType,
        String packageVersion,
        String artifactUri,
        String sha256,
        Long sizeBytes,
        List<String> compatibleHardware,
        String minFirmwareVersion,
        UUID modelVersionId,
        UUID gatewayId,
        String gatewayCode,
        String hardwareModel,
        String firmwareVersion,
        UUID nodeId,
        String nodeCode,
        String mcuModel,
        String nodeFirmwareVersion,
        UUID previousPackageId,
        Integer attemptNo,
        String status,
        BigDecimal progressPct,
        Boolean integrityOk,
        Boolean compatibilityOk,
        OffsetDateTime startedAt,
        OffsetDateTime finishedAt,
        BigDecimal durationS,
        String errorMessage,
        UUID initiatedBy,
        OffsetDateTime createdAt,
        Boolean rollbackSuccess) {
}
