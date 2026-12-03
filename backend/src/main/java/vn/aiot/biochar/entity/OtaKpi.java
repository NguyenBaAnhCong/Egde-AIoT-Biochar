package vn.aiot.biochar.entity;

import java.math.BigDecimal;

public record OtaKpi(
        String packageType,
        Long finished,
        Long succeeded,
        BigDecimal successRatePct,
        BigDecimal avgDurationMin,
        BigDecimal maxDurationMin,
        Long over10Min) {
}
