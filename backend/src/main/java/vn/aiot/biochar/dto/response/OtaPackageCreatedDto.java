package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/**
 * Kết quả tạo gói OTA.
 */
public record OtaPackageCreatedDto(
        @JsonProperty("package_id") UUID packageId) {
}
