package vn.aiot.biochar.common.constant;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Hằng số nghiệp vụ của TV6 (Embedded ML và OTA).
 */
public final class Tv6Constants {

    public static final String ML_API = "/api/v1/ml";
    public static final String OTA_API = "/api/v1/ota";

    public static final Set<String> TASK_TYPES = Set.of(
            "ANOMALY_DETECTION", "CLASSIFICATION", "FORECASTING", "REGRESSION");
    public static final Set<String> FRAMEWORKS = Set.of(
            "TFLITE", "TFLM", "ONNX", "SKLEARN", "EDGE_IMPULSE", "OTHER");
    public static final Set<String> QUANTIZATIONS = Set.of("FP32", "FP16", "INT8");
    public static final Set<String> SPLITS = Set.of("TRAIN", "VAL", "TEST", "FIELD");
    public static final Set<String> ENVIRONMENTS = Set.of("OFFLINE", "EDGE");
    public static final Set<String> METRIC_NAMES = Set.of(
            "ACCURACY", "PRECISION", "RECALL", "F1", "AUC", "RMSE", "MAE", "MAPE", "R2",
            "LATENCY_MS_AVG", "LATENCY_MS_P95", "RAM_KB", "FLASH_KB");
    public static final Set<String> RATIO_METRICS = Set.of("ACCURACY", "PRECISION", "RECALL", "F1", "AUC");
    public static final Set<String> NON_NEGATIVE_METRICS = Set.of(
            "RMSE", "MAE", "MAPE", "LATENCY_MS_AVG", "LATENCY_MS_P95", "RAM_KB", "FLASH_KB");
    public static final Set<String> APPROVABLE_VERSION_STATUSES = Set.of("TRAINED", "VALIDATING");
    public static final Set<String> USABLE_VERSION_STATUSES = Set.of("APPROVED", "DEPLOYED");

    public static final Set<String> PACKAGE_TYPES = Set.of("MODEL", "FIRMWARE", "CONFIG");
    public static final Set<String> DEPLOYMENT_STATUSES = Set.of(
            "PENDING", "DOWNLOADING", "VERIFY", "ACTIVE", "FAILED", "ROLLBACK");
    public static final Set<String> ROLLBACKABLE_STATUSES = Set.of("ACTIVE", "FAILED");
    public static final BigDecimal MAX_PROGRESS = BigDecimal.valueOf(100);

    public static final int MAX_INFERENCE_BATCH = 500;
    public static final int MAX_HARDWARE_ITEMS = 20;
    public static final int DEPLOYMENT_LIST_LIMIT = 200;
    public static final String SHA256_PATTERN = "(?i)^[0-9a-f]{64}$";

    private Tv6Constants() {
    }
}
