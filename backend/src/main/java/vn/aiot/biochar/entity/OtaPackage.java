package vn.aiot.biochar.entity;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record OtaPackage(
        UUID packageId,
        String packageCode,
        String packageType,
        UUID modelVersionId,
        String modelCode,
        String modelVersion,
        String modelVersionStatus,
        String modelArtifactSha256,
        String version,
        String artifactUri,
        String sha256,
        String signature,
        Long sizeBytes,
        List<String> compatibleHardware,
        String minFirmwareVersion,
        String releaseNotes,
        String status,
        UUID createdBy,
        OffsetDateTime createdAt) {
}
