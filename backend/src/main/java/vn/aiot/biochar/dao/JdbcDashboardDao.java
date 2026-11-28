package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dto.DashboardAcceptanceKpi;
import vn.aiot.biochar.dto.DashboardData;

@Repository
public class JdbcDashboardDao implements DashboardDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcDashboardDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public DashboardData findSummary() {
        List<DashboardAcceptanceKpi> kpis = jdbcTemplate.query("""
                SELECT kpi_code, name_vi, unit, comparator, target_value, current_value, passed
                  FROM reporting.v_acceptance_summary
                 ORDER BY kpi_code
                """, (rs, row) -> new DashboardAcceptanceKpi(
                rs.getString("kpi_code"),
                rs.getString("name_vi"),
                rs.getString("unit"),
                rs.getString("comparator"),
                rs.getBigDecimal("target_value"),
                rs.getBigDecimal("current_value"),
                rs.getObject("passed", Boolean.class)));
        List<Map<String, Object>> plots = jdbcTemplate.queryForList("""
                SELECT plot_id, plot_code, soil_type, site_code, treatment_code, biochar_dose_kg_m2,
                       node_code, node_status, last_seen_at, gateway_code, gateway_status, last_reading_at,
                       ph, ec, soil_moisture, n, p, k, sqi_value, health_class, sqi_date, open_alerts,
                       gateway_model_version
                  FROM reporting.v_dashboard_plots
                 ORDER BY plot_code
                """);
        Integer openAlerts = jdbcTemplate.queryForObject(
                "SELECT count(*)::int FROM alert.alerts WHERE status <> 'RESOLVED'", Integer.class);
        return new DashboardData(kpis, plots, openAlerts == null ? 0 : openAlerts);
    }
}
