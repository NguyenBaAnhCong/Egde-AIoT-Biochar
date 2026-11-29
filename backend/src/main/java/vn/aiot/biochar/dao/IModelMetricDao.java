package vn.aiot.biochar.dao;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.entity.ModelAcceptance;
import vn.aiot.biochar.entity.ModelMetric;

public interface IModelMetricDao {

    void upsert(UUID modelVersionId, List<ModelMetric> metrics);

    List<ModelAcceptance> getAcceptance(UUID modelVersionId);
}
