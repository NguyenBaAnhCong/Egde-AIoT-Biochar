package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ModelRequest(
        @JsonProperty("model_code") @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9._-]+$")
                String modelCode,
        @NotBlank @Size(max = 255) String name,
        @JsonProperty("task_type") @NotBlank String taskType,
        @NotBlank @Size(max = 64) String target,
        @Size(max = 64) String algorithm,
        String description) {
}
