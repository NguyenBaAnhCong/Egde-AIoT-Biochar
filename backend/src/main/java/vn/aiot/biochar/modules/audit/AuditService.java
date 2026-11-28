package vn.aiot.biochar.modules.audit;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.dao.AuditDao;
import vn.aiot.biochar.dto.AccessLogView;
import vn.aiot.biochar.dto.AuditLogDetail;
import vn.aiot.biochar.dto.AuditLogSummary;
import vn.aiot.biochar.dto.AuditSummary;
import vn.aiot.biochar.dto.Page;

@Service
public class AuditService {

    private final AuditDao auditDao;

    public AuditService(AuditDao auditDao) {
        this.auditDao = auditDao;
    }

    public Page<AuditLogSummary> auditLogs(
            String schema, String table, String operation, UUID actorId, String record,
            OffsetDateTime from, OffsetDateTime to, int page, int limit) {
        return auditDao.findAuditLogs(schema, table, operation, actorId, record, from, to, page, limit);
    }

    public AuditLogDetail auditLog(long id) {
        return auditDao.findAuditLog(id);
    }

    public Page<AccessLogView> accessLogs(
            String action, UUID userId, UUID apiKeyId, Integer status, String method,
            OffsetDateTime from, OffsetDateTime to, int page, int limit) {
        return auditDao.findAccessLogs(action, userId, apiKeyId, status, method, from, to, page, limit);
    }

    public AuditSummary summary() {
        return auditDao.findSummary();
    }

}
