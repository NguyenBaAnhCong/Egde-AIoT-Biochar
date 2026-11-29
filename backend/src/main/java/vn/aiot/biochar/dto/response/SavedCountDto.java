package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Số bản ghi đã lưu.
 */
public record SavedCountDto(
        @JsonProperty("saved") int saved) {
}
