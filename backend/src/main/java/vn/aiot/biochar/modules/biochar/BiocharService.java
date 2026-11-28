package vn.aiot.biochar.modules.biochar;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.dao.BiocharDao;
import vn.aiot.biochar.dto.PageResult;

@Service
public class BiocharService {
    private final BiocharDao dao;
    public BiocharService(BiocharDao dao) { this.dao = dao; }
    public PageResult list(String resource, Map<String, String> query) { return dao.list(resource, query); }
    public Map<String, Object> get(String resource, String id) { return dao.get(resource, id); }
    public Map<String, Object> create(String resource, UUID actorId, Map<String, Object> body) { return dao.create(resource, actorId, body); }
    public Map<String, Object> update(String resource, UUID actorId, String id, Map<String, Object> body) { return dao.update(resource, actorId, id, body); }
    public void delete(String resource, UUID actorId, String id) { dao.delete(resource, actorId, id); }
    public Map<String, Object> traceBatch(String id) { return dao.traceBatch(id); }
    public Map<String, Object> traceEnrichmentBatch(String id) { return dao.traceEnrichmentBatch(id); }
}
