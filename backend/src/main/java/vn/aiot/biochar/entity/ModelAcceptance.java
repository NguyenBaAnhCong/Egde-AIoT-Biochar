package vn.aiot.biochar.entity;

import java.math.BigDecimal;
import java.util.UUID;

public record ModelAcceptance(
        String modelCode,
        String taskType,
        String version,
        String status,
        UUID modelVersionId,
        BigDecimal accuracy,
        BigDecimal precision,
        BigDecimal recall,
        BigDecimal f1,
        Long inferenceCount,
        BigDecimal latencyMsAvg,
        BigDecimal latencyMsP95,
        Boolean accuracyOk,
        Boolean precisionOk,
        Boolean recallOk,
        Boolean f1Ok,
        Boolean latencyOk,
        Boolean passed) {
}
