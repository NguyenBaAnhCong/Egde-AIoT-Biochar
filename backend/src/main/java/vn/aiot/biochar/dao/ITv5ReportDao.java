package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;

public interface ITv5ReportDao {
    Map<String, Object> reportOptions();

    Long countReports();

    List<Map<String, Object>> reports(int limit, long offset);

    List<Map<String, Object>> reportKpis();

    Map<String, Object> reportScope(UUID experimentId, UUID treatmentId, UUID seasonId);

    List<Map<String, Object>> reportRows(
            String type, UUID experimentId, UUID treatmentId, UUID seasonId, LocalDate from, LocalDate to);

    UUID createReport(
            String type, String title, UUID experimentId, UUID seasonId, LocalDate from, LocalDate to,
            String parametersJson, String format, UUID actorId);

    int updateReportStatus(UUID reportId, String status, String fileUri, String error);

    Map<String, Object> reportFile(UUID reportId);
}
