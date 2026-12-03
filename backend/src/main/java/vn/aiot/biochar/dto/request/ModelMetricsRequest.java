package vn.aiot.biochar.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ModelMetricsRequest(@NotEmpty @Size(max = 64) List<@Valid ModelMetricRequest> metrics) {
}
