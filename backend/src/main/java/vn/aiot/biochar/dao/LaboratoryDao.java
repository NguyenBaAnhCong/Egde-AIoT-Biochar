package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import vn.aiot.biochar.dto.BulkActionResult;
import vn.aiot.biochar.dto.ImportResult;
import vn.aiot.biochar.dto.PageResult;
import vn.aiot.biochar.modules.auth.AppUser;

public interface LaboratoryDao {

    PageResult list(String resource, Map<String, String> query);

    Map<String, Object> get(String resource, String id);

    Map<String, Object> create(String resource, AppUser actor, Map<String, Object> body);

    Map<String, Object> update(
        String resource, AppUser actor, String id, Map<String, Object> body);

    void delete(String resource, AppUser actor, String id);

    Map<String, Object> applyResultAction(AppUser actor, String id, String action, String reason);

    BulkActionResult bulkAction(AppUser actor, String action, List<String> ids, String reason);

    Map<String, Object> sensorVsLab(Map<String, String> query);

    byte[] createImportTemplate();

    ImportResult importResults(AppUser actor, String fileBase64, Boolean dryRun);
}
