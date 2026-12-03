package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record Tv5AlertRule(
        String code,
        String name,
        String source,
        String parameter,
        String condition,
        BigDecimal low,
        BigDecimal high,
        List<String> classes,
        int windowMinutes,
        int cooldownMinutes,
        String severity,
        UUID plotId,
        String recommendationCategory,
        String recommendation,
        boolean active) {
}
