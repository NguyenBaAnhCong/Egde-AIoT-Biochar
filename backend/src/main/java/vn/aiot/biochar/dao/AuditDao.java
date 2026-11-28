package vn.aiot.biochar.dao;

import java.time.OffsetDateTime;
import java.util.UUID;
import vn.aiot.biochar.dto.AccessLogView;
import vn.aiot.biochar.dto.AuditLogDetail;
import vn.aiot.biochar.dto.AuditLogSummary;
import vn.aiot.biochar.dto.AuditSummary;
import vn.aiot.biochar.dto.Page;

public interface AuditDao {

    Page<AuditLogSummary> findAuditLogs(
        String schema, String table, String operation, UUID actorId, String record,
        OffsetDateTime from, OffsetDateTime to, int page, int limit);

    AuditLogDetail findAuditLog(long id);

    Page<AccessLogView> findAccessLogs(
        String action, UUID userId, UUID apiKeyId, Integer status, String method,
        OffsetDateTime from, OffsetDateTime to, int page, int limit);

    AuditSummary findSummary();
}
