package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/**
 * Kết quả tạo mô hình.
 */
public record ModelCreatedDto(
        @JsonProperty("model_id") UUID modelId) {
}
