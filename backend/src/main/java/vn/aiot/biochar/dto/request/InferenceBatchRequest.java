package vn.aiot.biochar.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InferenceBatchRequest(@NotEmpty @Size(max = 500) List<@Valid InferenceRequest> results) {
}
