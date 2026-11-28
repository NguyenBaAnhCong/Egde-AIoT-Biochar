package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

public record DashboardAcceptanceKpi(
        @JsonProperty("kpi_code") String kpiCode,
        @JsonProperty("name_vi") String nameVi,
        String unit,
        String comparator,
        @JsonProperty("target_value") BigDecimal targetValue,
        @JsonProperty("current_value") BigDecimal currentValue,
        Boolean passed) {
}
