package vn.aiot.biochar.dto.request;

import java.math.BigDecimal;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record Tv5AlertRuleRequest(String code, String name, String source, String parameter,
        String condition, String severity, BigDecimal low, BigDecimal high, List<String> classes,
        BigDecimal windowMinutes, BigDecimal cooldownMinutes, String category,
        String recommendation, String plotId, JsonNode active) {
}
