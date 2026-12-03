package vn.aiot.biochar.dao;

import java.util.Optional;
import java.util.UUID;
import vn.aiot.biochar.entity.Model;

public interface IModelDao extends IPaginationSortingDao<UUID, Model> {

    Optional<Model> findById(UUID modelId);

    Optional<UUID> findIdByCode(String modelCode);
}
