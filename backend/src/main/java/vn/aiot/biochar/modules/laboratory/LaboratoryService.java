package vn.aiot.biochar.modules.laboratory;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.dao.LaboratoryDao;
import vn.aiot.biochar.dto.BulkActionResult;
import vn.aiot.biochar.dto.ImportResult;
import vn.aiot.biochar.dto.PageResult;
import vn.aiot.biochar.modules.auth.AppUser;

@Service
public class LaboratoryService {
    private final LaboratoryDao dao;
    public LaboratoryService(LaboratoryDao dao) { this.dao = dao; }
    public PageResult list(String resource, Map<String, String> query) { return dao.list(resource, query); }
    public Map<String, Object> get(String resource, String id) { return dao.get(resource, id); }
    public Map<String, Object> create(String resource, AppUser actor, Map<String, Object> body) { return dao.create(resource, actor, body); }
    public Map<String, Object> update(String resource, AppUser actor, String id, Map<String, Object> body) { return dao.update(resource, actor, id, body); }
    public void delete(String resource, AppUser actor, String id) { dao.delete(resource, actor, id); }
    public Map<String, Object> applyResultAction(AppUser actor, String id, String action, String reason) { return dao.applyResultAction(actor, id, action, reason); }
    public BulkActionResult bulkAction(AppUser actor, String action, List<String> ids, String reason) { return dao.bulkAction(actor, action, ids, reason); }
    public Map<String, Object> sensorVsLab(Map<String, String> query) { return dao.sensorVsLab(query); }
    public byte[] createImportTemplate() { return dao.createImportTemplate(); }
    public ImportResult importResults(AppUser actor, String fileBase64, Boolean dryRun) { return dao.importResults(actor, fileBase64, dryRun); }
}
