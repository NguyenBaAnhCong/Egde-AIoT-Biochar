package vn.aiot.biochar.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RollbackRequest(@NotBlank @Size(max = 1000) String reason) {
}
