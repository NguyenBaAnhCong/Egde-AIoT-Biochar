package vn.aiot.biochar.rest;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dto.request.OtaPackageRequest;
import vn.aiot.biochar.dto.response.OtaKpiDto;
import vn.aiot.biochar.dto.response.OtaPackageCreatedDto;
import vn.aiot.biochar.dto.response.OtaPackageDetailDto;
import vn.aiot.biochar.dto.response.OtaPackageDto;
import vn.aiot.biochar.dto.response.StatusDto;

/** REST gói OTA (màn hình 11) — /api/v1/ota/packages và /api/v1/ota/kpis. */
public interface IOtaPackageRest {

    ApiResponse<List<OtaPackageDto>> getAll();

    ApiResponse<List<OtaKpiDto>> getKpis();

    ApiResponse<OtaPackageDetailDto> getById(UUID packageId);

    ResponseEntity<ApiResponse<OtaPackageCreatedDto>> create(OtaPackageRequest request);

    ApiResponse<StatusDto> release(UUID packageId);

    ApiResponse<StatusDto> revoke(UUID packageId);
}
