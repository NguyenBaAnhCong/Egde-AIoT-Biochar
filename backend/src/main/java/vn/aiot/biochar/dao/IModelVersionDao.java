package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.aiot.biochar.entity.ModelVersion;

public interface IModelVersionDao extends IGenericDao<UUID, ModelVersion> {

    Optional<ModelVersion> findById(UUID modelVersionId);

    List<ModelVersion> getByModelId(UUID modelId);

    /** Gọi hàm DB ml.approve_model_version (kiểm tra tiêu chí nghiệm thu). */
    void approve(UUID modelVersionId, UUID approverId);
}
