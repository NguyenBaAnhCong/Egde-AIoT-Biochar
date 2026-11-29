package vn.aiot.biochar.service.impl;

import static vn.aiot.biochar.common.util.Tv6Text.upper;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.IModelDao;
import vn.aiot.biochar.dao.IModelMetricDao;
import vn.aiot.biochar.dao.IModelVersionDao;
import vn.aiot.biochar.dto.request.ModelMetricRequest;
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
import vn.aiot.biochar.entity.Model;
import vn.aiot.biochar.entity.ModelMetric;
import vn.aiot.biochar.entity.ModelVersion;
import vn.aiot.biochar.mapper.Tv6Mapper;
import vn.aiot.biochar.service.IModelService;

@Service
public class ModelServiceImpl implements IModelService {

    private static final String MODEL_NOT_FOUND = "Không tìm thấy mô hình.";
    private static final String VERSION_NOT_FOUND = "Không tìm thấy phiên bản mô hình.";

    private final IModelDao modelDao;
    private final IModelVersionDao versionDao;
    private final IModelMetricDao metricDao;
    private final UserTransactionService transactions;

    public ModelServiceImpl(IModelDao modelDao, IModelVersionDao versionDao, IModelMetricDao metricDao,
                            UserTransactionService transactions) {
        this.modelDao = modelDao;
        this.versionDao = versionDao;
        this.metricDao = metricDao;
        this.transactions = transactions;
    }

    @Override
    public List<ModelDto> getAll() {
        return modelDao.getAll().stream().map(Tv6Mapper::toDto).toList();
    }

    @Override
    public ModelDetailDto getById(UUID modelId) {
        Model model = modelDao.findById(modelId).orElseThrow(() -> AppException.notFound(MODEL_NOT_FOUND));
        return Tv6Mapper.toDetailDto(model, versionDao.getByModelId(modelId));
    }

    @Override
    public ModelCreatedDto create(ModelRequest request, UUID actorId) {
        if (!Tv6Constants.TASK_TYPES.contains(upper(request.taskType()))) {
            throw AppException.badRequest("Loại tác vụ mô hình không hợp lệ.");
        }
        if (modelDao.findIdByCode(request.modelCode()).isPresent()) {
            throw AppException.conflict("Mã mô hình đã tồn tại.");
        }
        Model model = Tv6Mapper.toEntity(request, actorId);
        try {
            Model created = transactions.execute(actorId, "tv6-create-model", () -> modelDao.create(model));
            return new ModelCreatedDto(created.modelId());
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Mã mô hình đã tồn tại.");
        }
    }

    @Override
    public ModelVersionCreatedDto createVersion(UUID modelId, ModelVersionRequest request, UUID actorId) {
        if (!Tv6Constants.FRAMEWORKS.contains(upper(request.framework()))) {
            throw AppException.badRequest("Framework mô hình không hợp lệ.");
        }
        if (request.quantization() != null && !Tv6Constants.QUANTIZATIONS.contains(upper(request.quantization()))) {
            throw AppException.badRequest("Kiểu lượng tử hóa không hợp lệ.");
        }
        if (request.artifactSha256() == null || !request.artifactSha256().matches(Tv6Constants.SHA256_PATTERN)) {
            throw AppException.badRequest("SHA-256 phải gồm đúng 64 ký tự hex.");
        }
        if (request.sizeKb() != null && request.sizeKb().signum() <= 0) {
            throw AppException.badRequest("Kích thước artifact phải lớn hơn 0.");
        }
        if (modelDao.findById(modelId).isEmpty()) {
            throw AppException.notFound(MODEL_NOT_FOUND);
        }
        ModelVersion version = Tv6Mapper.toEntity(modelId, request);
        try {
            ModelVersion created = transactions.execute(actorId, "tv6-create-model-version",
                    () -> versionDao.create(version));
            return new ModelVersionCreatedDto(created.modelVersionId());
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Version này đã tồn tại cho mô hình.");
        }
    }

    @Override
    public SavedCountDto saveMetrics(UUID modelVersionId, ModelMetricsRequest request, UUID actorId) {
        if (versionDao.findById(modelVersionId).isEmpty()) {
            throw AppException.notFound(VERSION_NOT_FOUND);
        }
        Set<String> metricKeys = new HashSet<>();
        for (ModelMetricRequest metric : request.metrics()) {
            validateMetric(metric, metricKeys);
        }
        List<ModelMetric> metrics = request.metrics().stream().map(Tv6Mapper::toEntity).toList();
        transactions.execute(actorId, "tv6-save-model-metrics", () -> {
            metricDao.upsert(modelVersionId, metrics);
            return null;
        });
        return new SavedCountDto(metrics.size());
    }

    private void validateMetric(ModelMetricRequest metric, Set<String> metricKeys) {
        String split = upper(metric.split());
        String environment = upper(metric.environment());
        String name = upper(metric.metricName());
        if (!Tv6Constants.SPLITS.contains(split) || !Tv6Constants.ENVIRONMENTS.contains(environment)
                || !Tv6Constants.METRIC_NAMES.contains(name)) {
            throw AppException.badRequest("Split, environment hoặc metric name không hợp lệ.");
        }
        if (!metricKeys.add(split + "|" + environment + "|" + name)) {
            throw AppException.badRequest("Mỗi metric key chỉ được xuất hiện một lần trong batch.");
        }
        BigDecimal value = metric.metricValue();
        if (value == null) {
            throw AppException.badRequest("Giá trị metric không được để trống.");
        }
        if (Tv6Constants.RATIO_METRICS.contains(name)
                && (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0)) {
            throw AppException.badRequest(name + " phải nằm trong khoảng 0 đến 1.");
        }
        if (Tv6Constants.NON_NEGATIVE_METRICS.contains(name) && value.signum() < 0) {
            throw AppException.badRequest(name + " không được âm.");
        }
    }

    @Override
    public List<ModelAcceptanceDto> getAcceptance(UUID modelVersionId) {
        if (versionDao.findById(modelVersionId).isEmpty()) {
            throw AppException.notFound(VERSION_NOT_FOUND);
        }
        return metricDao.getAcceptance(modelVersionId).stream().map(Tv6Mapper::toDto).toList();
    }

    @Override
    public StatusDto approve(UUID modelVersionId, UUID actorId) {
        if (actorId == null) {
            throw AppException.unauthorized("Không xác định được người duyệt.");
        }
        transactions.execute(actorId, "tv6-approve-model-version", () -> {
            ModelVersion version = versionDao.findById(modelVersionId)
                    .orElseThrow(() -> AppException.notFound(VERSION_NOT_FOUND));
            if (!Tv6Constants.APPROVABLE_VERSION_STATUSES.contains(version.status())) {
                throw AppException.conflict("Chỉ duyệt được phiên bản TRAINED hoặc VALIDATING; phiên bản này đang "
                        + version.status() + ".");
            }
            versionDao.approve(modelVersionId, actorId);
            return null;
        });
        return new StatusDto("APPROVED");
    }
}
