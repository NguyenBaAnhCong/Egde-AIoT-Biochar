package vn.aiot.biochar.rest;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dto.request.InferenceBatchRequest;
import vn.aiot.biochar.dto.response.InferenceResultDto;
import vn.aiot.biochar.dto.response.SavedCountDto;

/** REST kết quả suy luận tại biên — /api/v1/ml/inference-results. */
public interface IInferenceRest {

    ApiResponse<List<InferenceResultDto>> search(UUID modelVersionId, String gatewayCode, Boolean anomalous,
                                                 int limit);

    ResponseEntity<ApiResponse<SavedCountDto>> record(InferenceBatchRequest request);
}
