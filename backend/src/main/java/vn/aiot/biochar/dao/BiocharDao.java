package vn.aiot.biochar.dao;

import java.util.Map;
import java.util.UUID;
import vn.aiot.biochar.dto.PageResult;

public interface BiocharDao {

    PageResult list(String resource, Map<String, String> query);

    Map<String, Object> get(String resource, String id);

    Map<String, Object> create(String resource, UUID actorId, Map<String, Object> body);

    Map<String, Object> update(String resource, UUID actorId, String id, Map<String, Object> body);

    void delete(String resource, UUID actorId, String id);

    Map<String, Object> traceBatch(String id);

    Map<String, Object> traceEnrichmentBatch(String id);
}
