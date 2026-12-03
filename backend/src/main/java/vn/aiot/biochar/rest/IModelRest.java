package vn.aiot.biochar.rest;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import vn.aiot.biochar.common.api.ApiResponse;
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

/** REST mô hình ML (màn hình 10) — đường dẫn gốc /api/v1/ml. */
public interface IModelRest {

    ApiResponse<List<ModelDto>> getAll();

    ApiResponse<ModelDetailDto> getById(UUID modelId);

    ResponseEntity<ApiResponse<ModelCreatedDto>> create(ModelRequest request);

    ResponseEntity<ApiResponse<ModelVersionCreatedDto>> createVersion(UUID modelId, ModelVersionRequest request);

    ApiResponse<SavedCountDto> saveMetrics(UUID versionId, ModelMetricsRequest request);

    ApiResponse<List<ModelAcceptanceDto>> getAcceptance(UUID versionId);

    ApiResponse<StatusDto> approve(UUID versionId);
}
