package vn.aiot.biochar.dao.impl;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dao.ITv5ReportDao;

@Repository
public class Tv5ReportDaoImpl implements ITv5ReportDao {
    private final JdbcTemplate jdbcTemplate;

    public Tv5ReportDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Map<String, Object> reportOptions() {
        return Map.of(
                "experiments", jdbcTemplate.queryForList("""
                        SELECT experiment_id, experiment_code, title
                        FROM experiment.experiments
                        ORDER BY experiment_code
                        """),
                "treatments", jdbcTemplate.queryForList("""
                        SELECT experiment_id, treatment_id, treatment_code, name
                        FROM experiment.treatments
                        ORDER BY treatment_code
                        """),
                "seasons", jdbcTemplate.queryForList("""
                        SELECT DISTINCT t.experiment_id, s.crop_season_id, s.season_code, p.plot_code
                        FROM experiment.treatment_applications a
                        JOIN experiment.treatments t USING (treatment_id)
                        JOIN farm.crop_seasons s USING (crop_season_id)
                        JOIN farm.plots p ON p.plot_id = s.plot_id
                        ORDER BY t.experiment_id, s.season_code, p.plot_code
                        """));
    }

    @Override
    public Long countReports() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM reporting.reports", Long.class);
    }

    @Override
    public List<Map<String, Object>> reports(int limit, long offset) {
        return jdbcTemplate.queryForList("""
                SELECT report_id, title, report_type, file_format, status, created_at,
                       parameters->>'error' AS error
                FROM reporting.reports
                ORDER BY created_at DESC, report_id
                LIMIT ? OFFSET ?
                """, limit, offset);
    }

    @Override
    public List<Map<String, Object>> reportKpis() {
        return jdbcTemplate.queryForList("""
                SELECT s.*, latest.measured_value
                FROM reporting.v_acceptance_summary s
                JOIN reporting.kpis k USING (kpi_code)
                LEFT JOIN LATERAL (
                    SELECT m.measured_value
                    FROM reporting.kpi_measurements m
                    WHERE m.kpi_id = k.kpi_id AND m.scope_type = 'SYSTEM'
                    ORDER BY m.measured_at DESC, m.measurement_id DESC
                    LIMIT 1
                ) latest ON true
                ORDER BY k.domain, s.kpi_code
                """);
    }

    @Override
    public Map<String, Object> reportScope(UUID experimentId, UUID treatmentId, UUID seasonId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT e.experiment_code, t.treatment_code, s.season_code
                FROM experiment.experiments e
                LEFT JOIN experiment.treatments t
                    ON t.experiment_id = e.experiment_id AND t.treatment_id = ?
                LEFT JOIN farm.crop_seasons s
                    ON s.crop_season_id = ? AND EXISTS (
                        SELECT 1
                        FROM experiment.treatment_applications a
                        JOIN experiment.treatments tr USING (treatment_id)
                        WHERE a.crop_season_id = s.crop_season_id
                          AND tr.experiment_id = e.experiment_id
                          AND (?::uuid IS NULL OR tr.treatment_id = ?)
                    )
                WHERE e.experiment_id = ?
                """, treatmentId, seasonId, treatmentId, treatmentId, experimentId);
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    @Override
    public List<Map<String, Object>> reportRows(
            String type, UUID experimentId, UUID treatmentId, UUID seasonId, LocalDate from, LocalDate to) {
        if ("TECHNICAL".equals(type)) {
            return jdbcTemplate.queryForList("""
                    SELECT t.treatment_code, p.plot_code, d.version_code, count(*)::integer AS n_days,
                           round(avg(s.sqi_value), 4) AS mean_sqi,
                           round(avg(s.coverage_pct), 2) AS mean_coverage
                    FROM sqi.sqi_scores s
                    JOIN experiment.treatments t USING (treatment_id)
                    JOIN farm.plots p USING (plot_id)
                    JOIN sqi.sqi_definitions d USING (definition_id)
                    WHERE t.experiment_id = ?
                      AND (?::uuid IS NULL OR t.treatment_id = ?)
                      AND (?::uuid IS NULL OR EXISTS (
                          SELECT 1
                          FROM experiment.treatment_applications a
                          WHERE a.crop_season_id = ? AND a.treatment_id = t.treatment_id
                            AND a.plot_id = p.plot_id AND a.effective_from <= s.period_start
                            AND (a.effective_to IS NULL OR a.effective_to > s.period_start)
                      ))
                      AND (?::date IS NULL OR s.period_start >=
                           (?::date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh'))
                      AND (?::date IS NULL OR s.period_start <
                           ((?::date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh'))
                    GROUP BY t.treatment_code, p.plot_code, d.version_code
                    ORDER BY t.treatment_code, p.plot_code, d.version_code
                    """, experimentId, treatmentId, treatmentId,
                    seasonId, seasonId, from, from, to, to);
        }
        String measures = "ECONOMIC".equals(type)
                ? "r.yield_t_ha, r.revenue_vnd_ha, r.total_cost_vnd_ha, r.profit_vnd_ha, r.bcr"
                : "r.carbon_sequestered_kg_ha";
        return jdbcTemplate.queryForList("""
                SELECT t.treatment_code, p.plot_code, %s
                FROM reporting.economic_results r
                JOIN experiment.treatments t USING (treatment_id)
                LEFT JOIN farm.plots p USING (plot_id)
                WHERE r.experiment_id = ?
                  AND (?::uuid IS NULL OR r.treatment_id = ?)
                  AND (?::uuid IS NULL OR r.crop_season_id = ?)
                ORDER BY t.treatment_code, p.plot_code
                """.formatted(measures), experimentId, treatmentId, treatmentId, seasonId, seasonId);
    }

    @Override
    public UUID createReport(
            String type, String title, UUID experimentId, UUID seasonId, LocalDate from, LocalDate to,
            String parametersJson, String format, UUID actorId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO reporting.reports
                    (report_type, title, experiment_id, crop_season_id, period_start, period_end,
                     parameters, file_format, generated_by, status)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, 'GENERATING')
                RETURNING report_id
                """, UUID.class, type, title, experimentId, seasonId, from, to,
                parametersJson, format, actorId);
    }

    @Override
    public int updateReportStatus(UUID reportId, String status, String fileUri, String error) {
        return jdbcTemplate.update("""
                UPDATE reporting.reports
                SET status = ?,
                    file_uri = COALESCE(?, file_uri),
                    generated_at = CASE WHEN ? = 'READY' THEN now() ELSE generated_at END,
                    parameters = CASE WHEN ?::text IS NULL THEN parameters
                                      ELSE COALESCE(parameters, '{}'::jsonb) || jsonb_build_object('error', ?::text) END
                WHERE report_id = ?
                """, status, fileUri, status, error, error, reportId);
    }

    @Override
    public Map<String, Object> reportFile(UUID reportId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT report_id, file_format, status, file_uri
                FROM reporting.reports
                WHERE report_id = ? AND status = 'READY'
                """, reportId);
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }
}
