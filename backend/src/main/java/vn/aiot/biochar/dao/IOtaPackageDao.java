package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.aiot.biochar.entity.OtaKpi;
import vn.aiot.biochar.entity.OtaPackage;

public interface IOtaPackageDao extends IPaginationSortingDao<UUID, OtaPackage> {

    Optional<OtaPackage> findById(UUID packageId);

    Optional<String> lockStatus(UUID packageId);

    int updateStatus(UUID packageId, String expectedStatus, String status);

    long countRunningOrActiveDeployments(UUID packageId);

    List<OtaKpi> getKpis();
}
