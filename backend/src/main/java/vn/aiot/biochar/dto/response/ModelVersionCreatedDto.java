package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/**
 * Kết quả tạo phiên bản mô hình.
 */
public record ModelVersionCreatedDto(
        @JsonProperty("model_version_id") UUID modelVersionId) {
}
