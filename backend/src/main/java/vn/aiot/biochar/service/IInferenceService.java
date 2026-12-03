package vn.aiot.biochar.service;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.dto.request.InferenceBatchRequest;
import vn.aiot.biochar.dto.response.InferenceResultDto;
import vn.aiot.biochar.dto.response.SavedCountDto;
import vn.aiot.biochar.wrapper.InferenceFilter;

/** Ghi nhận và tra cứu kết quả suy luận tại biên. */
public interface IInferenceService {

    List<InferenceResultDto> search(InferenceFilter filter);

    SavedCountDto record(InferenceBatchRequest request, UUID actorId);
}
