package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * KPI OTA theo loại gói.
 */
public record OtaKpiDto(
        @JsonProperty("package_type") String packageType,
        @JsonProperty("finished") Long finished,
        @JsonProperty("succeeded") Long succeeded,
        @JsonProperty("success_rate_pct") BigDecimal successRatePct,
        @JsonProperty("avg_duration_min") BigDecimal avgDurationMin,
        @JsonProperty("max_duration_min") BigDecimal maxDurationMin,
        @JsonProperty("over_10_min") Long over10Min) {
}
