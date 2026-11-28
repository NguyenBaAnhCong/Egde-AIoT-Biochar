package vn.aiot.biochar.dto;

import java.util.List;
import java.util.Map;

public record DashboardData(
        List<DashboardAcceptanceKpi> kpis, List<Map<String, Object>> plots, int openAlerts) {
}
