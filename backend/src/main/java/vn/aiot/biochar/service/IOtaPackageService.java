package vn.aiot.biochar.service;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.dto.request.OtaPackageRequest;
import vn.aiot.biochar.dto.response.OtaKpiDto;
import vn.aiot.biochar.dto.response.OtaPackageCreatedDto;
import vn.aiot.biochar.dto.response.OtaPackageDetailDto;
import vn.aiot.biochar.dto.response.OtaPackageDto;
import vn.aiot.biochar.dto.response.StatusDto;

/** Quản lý gói OTA: tạo, phát hành, thu hồi và KPI (màn hình 11). */
public interface IOtaPackageService {

    List<OtaPackageDto> getAll();

    List<OtaKpiDto> getKpis();

    OtaPackageDetailDto getById(UUID packageId);

    OtaPackageCreatedDto create(OtaPackageRequest request, UUID actorId);

    StatusDto release(UUID packageId, UUID actorId);

    StatusDto revoke(UUID packageId, UUID actorId);
}
