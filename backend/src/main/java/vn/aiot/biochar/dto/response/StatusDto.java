package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Trạng thái mới sau thao tác.
 */
public record StatusDto(
        @JsonProperty("status") String status) {
}
