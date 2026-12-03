package vn.aiot.biochar.service;

import java.util.List;
import java.util.UUID;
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

/** Quản lý mô hình ML, phiên bản, metric và duyệt nghiệm thu (màn hình 10). */
public interface IModelService {

    List<ModelDto> getAll();

    ModelDetailDto getById(UUID modelId);

    ModelCreatedDto create(ModelRequest request, UUID actorId);

    ModelVersionCreatedDto createVersion(UUID modelId, ModelVersionRequest request, UUID actorId);

    SavedCountDto saveMetrics(UUID modelVersionId, ModelMetricsRequest request, UUID actorId);

    List<ModelAcceptanceDto> getAcceptance(UUID modelVersionId);

    StatusDto approve(UUID modelVersionId, UUID actorId);
}
