package vn.aiot.biochar.dto;

import java.util.List;

public record DashboardAcceptance(
        int total, int passed, int failed, int pending, List<DashboardAcceptanceKpi> kpis) {
}
