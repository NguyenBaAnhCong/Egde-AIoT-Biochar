package vn.aiot.biochar.rest.impl;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
import vn.aiot.biochar.dto.request.ModelMetricsRequest;
import vn.aiot.biochar.dto.request.ModelRequest;
import vn.aiot.biochar.dto.request.ModelVersionRequest;
import vn.aiot.biochar.dto.response.ModelAcceptanceDto;
import vn.aiot.biochar.dto.response.ModelCreatedDto;
import vn.aiot.biochar.dto.response.ModelDetailDto;
import vn.aiot.biochar.dto.response.ModelDto;
import vn.aiot.biochar.dto.response.ModelVersionCreatedDto;
import vn.aiot.biochar.dto.response.SavedCountDto;
import vn.aiot.biochar.dto.response.StatusDto;
import vn.aiot.biochar.rest.IModelRest;
import vn.aiot.biochar.service.IModelService;

@RestController
@RequestMapping(Tv6Constants.ML_API)
public class ModelRestImpl implements IModelRest {

    private final IModelService modelService;

    public ModelRestImpl(IModelService modelService) {
        this.modelService = modelService;
    }

    @Override
    @GetMapping("/models")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<List<ModelDto>> getAll() {
        return ApiResponse.of(modelService.getAll());
    }

    @Override
    @GetMapping("/models/{modelId}")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<ModelDetailDto> getById(@PathVariable UUID modelId) {
        return ApiResponse.of(modelService.getById(modelId));
    }

    @Override
    @PostMapping("/models")
    @PreAuthorize("hasAuthority('ml.write')")
    public ResponseEntity<ApiResponse<ModelCreatedDto>> create(@Valid @RequestBody ModelRequest request) {
        ModelCreatedDto created = modelService.create(request, Tv6Actor.userId());
        return ResponseEntity.created(URI.create(Tv6Constants.ML_API + "/models/" + created.modelId()))
                .body(ApiResponse.of(created));
    }

    @Override
    @PostMapping("/models/{modelId}/versions")
    @PreAuthorize("hasAuthority('ml.write')")
    public ResponseEntity<ApiResponse<ModelVersionCreatedDto>> createVersion(
            @PathVariable UUID modelId, @Valid @RequestBody ModelVersionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.of(modelService.createVersion(modelId, request, Tv6Actor.userId())));
    }

    @Override
    @PostMapping("/versions/{versionId}/metrics")
    @PreAuthorize("hasAuthority('ml.write')")
    public ApiResponse<SavedCountDto> saveMetrics(
            @PathVariable UUID versionId, @Valid @RequestBody ModelMetricsRequest request) {
        return ApiResponse.of(modelService.saveMetrics(versionId, request, Tv6Actor.userId()));
    }

    @Override
    @GetMapping("/versions/{versionId}/acceptance")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<List<ModelAcceptanceDto>> getAcceptance(@PathVariable UUID versionId) {
        return ApiResponse.of(modelService.getAcceptance(versionId));
    }

    @Override
    @PostMapping("/versions/{versionId}/approve")
    @PreAuthorize("hasAuthority('ml.approve')")
    public ApiResponse<StatusDto> approve(@PathVariable UUID versionId) {
        return ApiResponse.of(modelService.approve(versionId, Tv6Actor.userId()));
    }
}
