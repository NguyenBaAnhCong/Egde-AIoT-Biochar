package vn.aiot.biochar.modules.dashboard;

import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dao.DashboardDao;
import vn.aiot.biochar.dto.DashboardAcceptance;
import vn.aiot.biochar.dto.DashboardData;
import vn.aiot.biochar.dto.DashboardSummary;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardDao dashboardDao;

    public DashboardController(DashboardDao dashboardDao) {
        this.dashboardDao = dashboardDao;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('reporting.read')")
    public ApiResponse<DashboardSummary> summary() {
        DashboardData data = dashboardDao.findSummary();
        var kpis = data.kpis();
        int passed = (int) kpis.stream().filter(kpi -> Boolean.TRUE.equals(kpi.passed())).count();
        int failed = (int) kpis.stream().filter(kpi -> Boolean.FALSE.equals(kpi.passed())).count();
        DashboardAcceptance acceptance =
                new DashboardAcceptance(kpis.size(), passed, failed, kpis.size() - passed - failed, kpis);
        return ApiResponse.of(new DashboardSummary(
                Instant.now(), acceptance, data.plots(), data.openAlerts()));
    }
}
