package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Một dòng trong danh sách mô hình ML.
 */
public record ModelDto(
        @JsonProperty("model_id") UUID modelId,
        @JsonProperty("model_code") String modelCode,
        @JsonProperty("name") String name,
        @JsonProperty("task_type") String taskType,
        @JsonProperty("target") String target,
        @JsonProperty("algorithm") String algorithm,
        @JsonProperty("description") String description,
        @JsonProperty("created_at") OffsetDateTime createdAt,
        @JsonProperty("version_count") Long versionCount,
        @JsonProperty("latest_version_at") OffsetDateTime latestVersionAt) {
}
