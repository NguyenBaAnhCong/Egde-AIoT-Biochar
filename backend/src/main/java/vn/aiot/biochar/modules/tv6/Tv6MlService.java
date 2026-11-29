package vn.aiot.biochar.modules.tv6;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.Tv6MlDao;
import vn.aiot.biochar.dao.Tv6MlDao.InferenceInput;
import vn.aiot.biochar.dao.Tv6MlDao.MetricInput;
import vn.aiot.biochar.dao.Tv6MlDao.ModelInput;
import vn.aiot.biochar.dao.Tv6MlDao.VersionInput;

@Service
public class Tv6MlService {

    private static final Set<String> TASK_TYPES = Set.of(
            "ANOMALY_DETECTION", "CLASSIFICATION", "FORECASTING", "REGRESSION");
    private static final Set<String> FRAMEWORKS = Set.of(
            "TFLITE", "TFLM", "ONNX", "SKLEARN", "EDGE_IMPULSE", "OTHER");
    private static final Set<String> QUANTIZATIONS = Set.of("FP32", "FP16", "INT8");
    private static final Set<String> SPLITS = Set.of("TRAIN", "VAL", "TEST", "FIELD");
    private static final Set<String> ENVIRONMENTS = Set.of("OFFLINE", "EDGE");
    private static final Set<String> METRIC_NAMES = Set.of(
            "ACCURACY", "PRECISION", "RECALL", "F1", "AUC", "RMSE", "MAE", "MAPE", "R2",
            "LATENCY_MS_AVG", "LATENCY_MS_P95", "RAM_KB", "FLASH_KB");

    private final Tv6MlDao dao;
    private final UserTransactionService transactions;

    public Tv6MlService(Tv6MlDao dao, UserTransactionService transactions) {
        this.dao = dao;
        this.transactions = transactions;
    }

    public List<Map<String, Object>> models() {
        return dao.models();
    }

    public Map<String, Object> model(UUID modelId) {
        Map<String, Object> model = dao.model(modelId)
                .orElseThrow(() -> AppException.notFound("Không tìm thấy mô hình."));
        model.put("versions", dao.versions(modelId));
        return model;
    }

    public UUID createModel(ModelInput input, UUID actorId) {
        String taskType = upper(input.taskType());
        if (!TASK_TYPES.contains(taskType)) {
            throw AppException.badRequest("Loại tác vụ mô hình không hợp lệ.");
        }
        if (dao.modelIdByCode(input.modelCode()).isPresent()) {
            throw AppException.conflict("Mã mô hình đã tồn tại.");
        }
        ModelInput normalized = new ModelInput(input.modelCode().trim(), input.name().trim(), taskType,
                input.target().trim(), trimToNull(input.algorithm()), trimToNull(input.description()));
        try {
            return transactions.execute(actorId, "tv6-create-model", () -> dao.createModel(normalized, actorId));
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Mã mô hình đã tồn tại.");
        }
    }

    public UUID createVersion(UUID modelId, VersionInput input, UUID actorId) {
        if (!FRAMEWORKS.contains(upper(input.framework()))) {
            throw AppException.badRequest("Framework mô hình không hợp lệ.");
        }
        if (input.quantization() != null && !QUANTIZATIONS.contains(upper(input.quantization()))) {
            throw AppException.badRequest("Kiểu lượng tử hóa không hợp lệ.");
        }
        if (input.artifactSha256() == null || !input.artifactSha256().matches("(?i)^[0-9a-f]{64}$")) {
            throw AppException.badRequest("SHA-256 phải gồm đúng 64 ký tự hex.");
        }
        if (input.sizeKb() != null && input.sizeKb().signum() <= 0) {
            throw AppException.badRequest("Kích thước artifact phải lớn hơn 0.");
        }
        if (dao.model(modelId).isEmpty()) {
            throw AppException.notFound("Không tìm thấy mô hình.");
        }
        VersionInput normalized = new VersionInput(input.version().trim(), input.datasetVersionId(),
                upper(input.framework()), input.quantization() == null ? null : upper(input.quantization()),
                input.artifactUri().trim(), input.artifactSha256().toLowerCase(Locale.ROOT), input.sizeKb(),
                input.inputSchema(), input.outputSchema(), input.hyperparameters(),
                trimToNull(input.targetHardware()), trimToNull(input.minFirmwareVersion()));
        try {
            return transactions.execute(actorId, "tv6-create-model-version",
                    () -> dao.createVersion(modelId, normalized));
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Version này đã tồn tại cho mô hình.");
        }
    }

    public void upsertMetrics(UUID modelVersionId, List<MetricInput> metrics, UUID actorId) {
        if (dao.modelVersion(modelVersionId).isEmpty()) {
            throw AppException.notFound("Không tìm thấy phiên bản mô hình.");
        }
        Set<String> metricKeys = new HashSet<>();
        for (MetricInput metric : metrics) {
            if (!SPLITS.contains(upper(metric.split()))
                    || !ENVIRONMENTS.contains(upper(metric.environment()))
                    || !METRIC_NAMES.contains(upper(metric.metricName()))) {
                throw AppException.badRequest("Split, environment hoặc metric name không hợp lệ.");
            }
            String metricKey = upper(metric.split()) + "|" + upper(metric.environment())
                    + "|" + upper(metric.metricName());
            if (!metricKeys.add(metricKey)) {
                throw AppException.badRequest("Mỗi metric key chỉ được xuất hiện một lần trong batch.");
            }
            if (metric.metricValue() == null) {
                throw AppException.badRequest("Giá trị metric không được để trống.");
            }
            String name = upper(metric.metricName());
            if (Set.of("ACCURACY", "PRECISION", "RECALL", "F1", "AUC").contains(name)
                    && (metric.metricValue().compareTo(BigDecimal.ZERO) < 0
                        || metric.metricValue().compareTo(BigDecimal.ONE) > 0)) {
                throw AppException.badRequest(name + " phải nằm trong khoảng 0 đến 1.");
            }
            if (Set.of("RMSE", "MAE", "MAPE", "LATENCY_MS_AVG", "LATENCY_MS_P95", "RAM_KB", "FLASH_KB")
                    .contains(name) && metric.metricValue().signum() < 0) {
                throw AppException.badRequest(name + " không được âm.");
            }
        }
        List<MetricInput> normalized = metrics.stream()
                .map(metric -> new MetricInput(metric.datasetVersionId(), upper(metric.split()),
                        upper(metric.environment()), upper(metric.metricName()), metric.metricValue(), metric.perClass()))
                .toList();
        transactions.execute(actorId, "tv6-save-model-metrics", () -> {
            dao.upsertMetrics(modelVersionId, normalized);
            return null;
        });
    }

    public List<Map<String, Object>> acceptance(UUID modelVersionId) {
        if (dao.modelVersion(modelVersionId).isEmpty()) {
            throw AppException.notFound("Không tìm thấy phiên bản mô hình.");
        }
        return dao.acceptance(modelVersionId);
    }

    public void approve(UUID modelVersionId, UUID actorId) {
        if (actorId == null) {
            throw AppException.unauthorized("Không xác định được người duyệt.");
        }
        transactions.execute(actorId, "tv6-approve-model-version", () -> {
            Map<String, Object> version = dao.modelVersion(modelVersionId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy phiên bản mô hình."));
            Object status = version.get("status");
            if (!"TRAINED".equals(status) && !"VALIDATING".equals(status)) {
                throw AppException.conflict("Chỉ duyệt được phiên bản TRAINED hoặc VALIDATING; phiên bản này đang "
                        + status + ".");
            }
            dao.approveVersion(modelVersionId, actorId);
            return null;
        });
    }

    public List<Map<String, Object>> inferenceResults(
            UUID modelVersionId, String gatewayCode, Boolean anomalous, int limit) {
        if (limit < 1 || limit > 500) {
            throw AppException.badRequest("limit phải nằm trong khoảng 1 đến 500.");
        }
        return dao.inferenceResults(modelVersionId, trimToNull(gatewayCode), anomalous, limit);
    }

    public int recordInferenceResults(List<InferenceInput> results, UUID actorId) {
        if (results.isEmpty() || results.size() > 500) {
            throw AppException.badRequest("Batch suy luận phải có từ 1 đến 500 kết quả.");
        }
        for (InferenceInput result : results) {
            Map<String, Object> version = dao.modelVersion(result.modelVersionId())
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy phiên bản mô hình."));
            if (!Set.of("APPROVED", "DEPLOYED").contains(version.get("status"))) {
                throw AppException.conflict("Chỉ phiên bản APPROVED hoặc DEPLOYED mới được ghi nhận suy luận.");
            }
            if (!upper(result.taskType()).equals(version.get("task_type"))) {
                throw AppException.badRequest("task_type của kết quả không khớp với mô hình.");
            }
            if (dao.gatewayId(result.gatewayCode()).isEmpty()) {
                throw AppException.badRequest("Không tìm thấy gateway " + result.gatewayCode() + ".");
            }
        }
        List<InferenceInput> normalized = results.stream()
                .map(result -> new InferenceInput(result.modelVersionId(), result.gatewayCode(), result.nodeId(),
                        result.plotId(), result.inferredAt(), upper(result.taskType()), result.inputRecordId(),
                        result.inputReadingId(), result.inputFeatures(), result.prediction(), result.predictedLabel(),
                        result.confidence(), result.anomalyScore(), result.isAnomaly(), result.latencyMs(),
                        result.groundTruthLabel()))
                .toList();
        return transactions.execute(actorId, "tv6-record-inference-results", () -> {
            dao.insertInferenceResults(normalized);
            return normalized.size();
        });
    }

    private String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
