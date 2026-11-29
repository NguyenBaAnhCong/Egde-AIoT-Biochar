package vn.aiot.biochar.service.impl;

import static vn.aiot.biochar.common.util.Tv6Text.trimToNull;
import static vn.aiot.biochar.common.util.Tv6Text.upper;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.IEdgeDeviceDao;
import vn.aiot.biochar.dao.IInferenceResultDao;
import vn.aiot.biochar.dao.IModelVersionDao;
import vn.aiot.biochar.dto.request.InferenceBatchRequest;
import vn.aiot.biochar.dto.request.InferenceRequest;
import vn.aiot.biochar.dto.response.InferenceResultDto;
import vn.aiot.biochar.dto.response.SavedCountDto;
import vn.aiot.biochar.entity.InferenceResult;
import vn.aiot.biochar.entity.ModelVersion;
import vn.aiot.biochar.mapper.Tv6Mapper;
import vn.aiot.biochar.service.IInferenceService;
import vn.aiot.biochar.wrapper.InferenceFilter;

@Service
public class InferenceServiceImpl implements IInferenceService {

    private final IInferenceResultDao inferenceDao;
    private final IModelVersionDao versionDao;
    private final IEdgeDeviceDao deviceDao;
    private final UserTransactionService transactions;

    public InferenceServiceImpl(IInferenceResultDao inferenceDao, IModelVersionDao versionDao,
                                IEdgeDeviceDao deviceDao, UserTransactionService transactions) {
        this.inferenceDao = inferenceDao;
        this.versionDao = versionDao;
        this.deviceDao = deviceDao;
        this.transactions = transactions;
    }

    @Override
    public List<InferenceResultDto> search(InferenceFilter filter) {
        if (filter.limit() < 1 || filter.limit() > Tv6Constants.MAX_INFERENCE_BATCH) {
            throw AppException.badRequest("limit phải nằm trong khoảng 1 đến 500.");
        }
        InferenceFilter normalized = new InferenceFilter(filter.modelVersionId(), trimToNull(filter.gatewayCode()),
                filter.anomalous(), filter.limit());
        return inferenceDao.find(normalized).stream().map(Tv6Mapper::toDto).toList();
    }

    @Override
    public SavedCountDto record(InferenceBatchRequest request, UUID actorId) {
        List<InferenceRequest> results = request.results();
        if (results == null || results.isEmpty() || results.size() > Tv6Constants.MAX_INFERENCE_BATCH) {
            throw AppException.badRequest("Batch suy luận phải có từ 1 đến 500 kết quả.");
        }
        for (InferenceRequest result : results) {
            ModelVersion version = versionDao.findById(result.modelVersionId())
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy phiên bản mô hình."));
            if (!Tv6Constants.USABLE_VERSION_STATUSES.contains(version.status())) {
                throw AppException.conflict("Chỉ phiên bản APPROVED hoặc DEPLOYED mới được ghi nhận suy luận.");
            }
            if (!upper(result.taskType()).equals(version.taskType())) {
                throw AppException.badRequest("task_type của kết quả không khớp với mô hình.");
            }
            if (deviceDao.getGateway(result.gatewayCode()).isEmpty()) {
                throw AppException.badRequest("Không tìm thấy gateway " + result.gatewayCode() + ".");
            }
        }
        List<InferenceResult> entities = results.stream().map(Tv6Mapper::toEntity).toList();
        int saved = transactions.execute(actorId, "tv6-record-inference-results", () -> {
            inferenceDao.createBatch(entities);
            return entities.size();
        });
        return new SavedCountDto(saved);
    }
}
