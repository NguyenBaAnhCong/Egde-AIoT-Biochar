package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ResetPasswordResult(
        boolean reset,
        @JsonProperty("temporary_password") String temporaryPassword,
        String warning) {
}
