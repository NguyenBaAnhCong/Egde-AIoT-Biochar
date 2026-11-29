package vn.aiot.biochar.dao;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.entity.InferenceResult;
import vn.aiot.biochar.wrapper.InferenceFilter;

public interface IInferenceResultDao extends IPaginationSortingDao<UUID, InferenceResult> {

    List<InferenceResult> find(InferenceFilter filter);

    void createBatch(List<InferenceResult> results);
}
