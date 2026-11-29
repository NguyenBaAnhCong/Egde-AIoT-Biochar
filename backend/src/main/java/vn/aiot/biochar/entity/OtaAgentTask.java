package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OtaAgentTask(
        UUID deploymentId,
        String status,
        BigDecimal progressPct,
        UUID gatewayId,
        String gatewayCode,
        String hardwareModel,
        String firmwareVersion,
        UUID nodeId,
        String mcuModel,
        String nodeFirmwareVersion,
        UUID packageId,
        String packageCode,
        String packageType,
        UUID modelVersionId,
        String version,
        String artifactUri,
        String sha256,
        Long sizeBytes,
        List<String> compatibleHardware,
        String minFirmwareVersion,
        UUID previousPackageId,
        String previousPackageCode,
        String previousPackageType,
        UUID previousModelVersionId,
        String previousVersion,
        String previousArtifactUri,
        String previousSha256,
        Long previousSizeBytes,
        List<String> previousCompatibleHardware,
        String previousMinFirmwareVersion) {
}
