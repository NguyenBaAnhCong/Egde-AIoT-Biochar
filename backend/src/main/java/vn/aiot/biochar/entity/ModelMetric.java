package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.util.UUID;

public record ModelMetric(
        UUID modelVersionId,
        UUID datasetVersionId,
        String split,
        String environment,
        String metricName,
        BigDecimal metricValue,
        Object perClass) {
}
