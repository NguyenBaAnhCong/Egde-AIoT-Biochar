package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Chi tiết mô hình kèm các phiên bản.
 */
public record ModelDetailDto(
        @JsonProperty("model_id") UUID modelId,
        @JsonProperty("model_code") String modelCode,
        @JsonProperty("name") String name,
        @JsonProperty("task_type") String taskType,
        @JsonProperty("target") String target,
        @JsonProperty("algorithm") String algorithm,
        @JsonProperty("description") String description,
        @JsonProperty("created_at") OffsetDateTime createdAt,
        @JsonProperty("versions") List<ModelVersionDto> versions) {
}
