package vn.aiot.biochar.rest.impl;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.util.Tv6Actor;
import vn.aiot.biochar.dto.request.InferenceBatchRequest;
import vn.aiot.biochar.dto.response.InferenceResultDto;
import vn.aiot.biochar.dto.response.SavedCountDto;
import vn.aiot.biochar.rest.IInferenceRest;
import vn.aiot.biochar.service.IInferenceService;
import vn.aiot.biochar.wrapper.InferenceFilter;

@RestController
@RequestMapping(Tv6Constants.ML_API + "/inference-results")
public class InferenceRestImpl implements IInferenceRest {

    private final IInferenceService inferenceService;

    public InferenceRestImpl(IInferenceService inferenceService) {
        this.inferenceService = inferenceService;
    }

    @Override
    @GetMapping
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<List<InferenceResultDto>> search(
            @RequestParam(required = false) UUID modelVersionId,
            @RequestParam(required = false) String gatewayCode,
            @RequestParam(required = false) Boolean anomalous,
            @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.of(inferenceService.search(
                new InferenceFilter(modelVersionId, gatewayCode, anomalous, limit)));
    }

    @Override
    @PostMapping
    @PreAuthorize("hasAuthority('ml.write') or hasAuthority('SCOPE_ml.inference')")
    public ResponseEntity<ApiResponse<SavedCountDto>> record(@Valid @RequestBody InferenceBatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.of(inferenceService.record(request, Tv6Actor.userId())));
    }
}
