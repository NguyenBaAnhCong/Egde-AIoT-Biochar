package vn.aiot.biochar.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

public record ReferenceParameterView(
        @JsonProperty("parameter_code") String parameterCode,
        @JsonProperty("name_vi") String nameVi,
        String unit,
        String category,
        @JsonProperty("physical_min") BigDecimal physicalMin,
        @JsonProperty("physical_max") BigDecimal physicalMax,
        String description) {
}
