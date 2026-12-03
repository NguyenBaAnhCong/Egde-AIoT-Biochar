package vn.aiot.biochar.entity;

import java.time.OffsetDateTime;
import java.util.UUID;

public record Model(
        UUID modelId,
        String modelCode,
        String name,
        String taskType,
        String target,
        String algorithm,
        String description,
        UUID ownerId,
        OffsetDateTime createdAt,
        Long versionCount,
        OffsetDateTime latestVersionAt) {
}
