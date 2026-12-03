package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

public record Tv5SqiDefinitionRequest(String code, String name, BigDecimal coverage, String description,
        List<Indicator> indicators, List<ScoreClass> classes) {
    public record Indicator(@JsonProperty("parameter_code") String parameterCode, String source,
            @JsonProperty("scoring_function") String scoringFunction,
            @JsonProperty("lower_limit") BigDecimal lowerLimit, @JsonProperty("upper_limit") BigDecimal upperLimit,
            @JsonProperty("optimum_low") BigDecimal optimumLow, @JsonProperty("optimum_high") BigDecimal optimumHigh,
            BigDecimal weight) {
    }

    public record ScoreClass(@JsonProperty("class_code") String classCode,
            @JsonProperty("min_value") BigDecimal minValue, @JsonProperty("max_value") BigDecimal maxValue) {
    }
}
