package vn.aiot.biochar.rest.impl;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.util.Tv6Actor;
import vn.aiot.biochar.dto.request.OtaPackageRequest;
import vn.aiot.biochar.dto.response.OtaKpiDto;
import vn.aiot.biochar.dto.response.OtaPackageCreatedDto;
import vn.aiot.biochar.dto.response.OtaPackageDetailDto;
import vn.aiot.biochar.dto.response.OtaPackageDto;
import vn.aiot.biochar.dto.response.StatusDto;
import vn.aiot.biochar.rest.IOtaPackageRest;
import vn.aiot.biochar.service.IOtaPackageService;

@RestController
@RequestMapping(Tv6Constants.OTA_API)
public class OtaPackageRestImpl implements IOtaPackageRest {

    private final IOtaPackageService packageService;

    public OtaPackageRestImpl(IOtaPackageService packageService) {
        this.packageService = packageService;
    }

    @Override
    @GetMapping("/packages")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<List<OtaPackageDto>> getAll() {
        return ApiResponse.of(packageService.getAll());
    }

    @Override
    @GetMapping("/kpis")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<List<OtaKpiDto>> getKpis() {
        return ApiResponse.of(packageService.getKpis());
    }

    @Override
    @GetMapping("/packages/{packageId}")
    @PreAuthorize("hasAuthority('ota.read')")
    public ApiResponse<OtaPackageDetailDto> getById(@PathVariable UUID packageId) {
        return ApiResponse.of(packageService.getById(packageId));
    }

    @Override
    @PostMapping("/packages")
    @PreAuthorize("hasAuthority('ota.write')")
    public ResponseEntity<ApiResponse<OtaPackageCreatedDto>> create(@Valid @RequestBody OtaPackageRequest request) {
        OtaPackageCreatedDto created = packageService.create(request, Tv6Actor.userId());
        return ResponseEntity.created(URI.create(Tv6Constants.OTA_API + "/packages/" + created.packageId()))
                .body(ApiResponse.of(created));
    }

    @Override
    @PostMapping("/packages/{packageId}/release")
    @PreAuthorize("hasAuthority('ota.write')")
    public ApiResponse<StatusDto> release(@PathVariable UUID packageId) {
        return ApiResponse.of(packageService.release(packageId, Tv6Actor.userId()));
    }

    @Override
    @PostMapping("/packages/{packageId}/revoke")
    @PreAuthorize("hasAuthority('ota.write')")
    public ApiResponse<StatusDto> revoke(@PathVariable UUID packageId) {
        return ApiResponse.of(packageService.revoke(packageId, Tv6Actor.userId()));
    }
}
