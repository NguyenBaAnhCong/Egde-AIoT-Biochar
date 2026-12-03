package vn.aiot.biochar.modules.tv5;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.ITv5AlertDao;
import vn.aiot.biochar.entity.Tv5AlertRule;
import vn.aiot.biochar.dto.request.Tv5AlertRuleRequest;
import vn.aiot.biochar.dto.request.Tv5AlertStatusRequest;
import vn.aiot.biochar.dto.request.Tv5RecommendationStatusRequest;

@Service
public class Tv5AlertService {

    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    private static final Set<String> SOURCES = Set.of("SENSOR", "SQI", "ML", "DEVICE");
    private static final Set<String> STATUSES = Set.of("OPEN", "ACK", "RESOLVED");
    private static final Set<String> FILTER_SOURCES = Set.of("SENSOR", "SQI", "ML", "DEVICE", "DATA_QUALITY");
    private static final Set<String> SENSOR_PARAMETERS =
            Set.of("PH", "EC", "MOISTURE", "N", "P", "K", "SOIL_TEMP");
    private static final Set<String> CATEGORIES = Set.of(
            "IRRIGATION", "FERTILIZATION", "BIOCHAR_DOSE", "LIMING", "DRAINAGE",
            "DEVICE_MAINTENANCE", "RECALIBRATION", "OTHER");
    private static final Map<String, Set<String>> CONDITIONS = Map.of(
            "SENSOR", Set.of("LT", "GT", "OUTSIDE"),
            "SQI", Set.of("LT", "GT", "OUTSIDE", "CLASS_IN"),
            "ML", Set.of("ANOMALY"),
            "DEVICE", Set.of("OFFLINE"));

    private final ITv5AlertDao tv5Dao;
    private final UserTransactionService transactions;

    public Tv5AlertService(ITv5AlertDao tv5Dao, UserTransactionService transactions) {
        this.tv5Dao = tv5Dao;
        this.transactions = transactions;
    }

    public record PageResult(List<Map<String, Object>> rows, int page, int limit, long total) {
    }

    public Map<String, Object> summary() {
        return tv5Dao.alertSummary();
    }

    public PageResult alerts(Map<String, String> filters) {
        Page page = page(filters);
        String status = optionalEnum(filters.get("status"), STATUSES, "status");
        String severity = optionalEnum(filters.get("severity"), SEVERITIES, "severity");
        String source = optionalEnum(filters.get("source"), FILTER_SOURCES, "source");
        Long total = tv5Dao.countAlerts(status, severity, source);
        List<Map<String, Object>> rows = tv5Dao.alerts(status, severity, source, page.limit(), page.offset());
        return new PageResult(rows, page.page(), page.limit(), total == null ? 0 : total);
    }

    public List<Map<String, Object>> rules() {
        return tv5Dao.alertRules();
    }

    public Map<String, Object> createRule(UUID actorId, Tv5AlertRuleRequest body) {
        Tv5AlertRule rule = rule(body);
        try {
            UUID id = transactions.execute(actorId, "Tạo luật cảnh báo", () -> tv5Dao.createAlertRule(rule, actorId));
            return tv5Dao.alertRule(id);
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Mã luật cảnh báo đã được sử dụng.");
        }
    }

    public Map<String, Object> updateRule(UUID actorId, UUID ruleId, Tv5AlertRuleRequest body) {
        Tv5AlertRule rule = rule(body);
        return transactions.execute(actorId, "Cập nhật luật cảnh báo", () -> {
            if (tv5Dao.alertRule(ruleId).isEmpty()) {
                throw AppException.notFound("Không tìm thấy luật cảnh báo.");
            }
            try {
                if (tv5Dao.updateAlertRule(ruleId, rule) == 0) {
                    throw AppException.notFound("Không tìm thấy luật cảnh báo.");
                }
            } catch (DuplicateKeyException exception) {
                throw AppException.conflict("Mã luật cảnh báo đã được sử dụng.");
            }
            return tv5Dao.alertRule(ruleId);
        });
    }

    public Map<String, Object> changeAlert(UUID actorId, UUID alertId, Tv5AlertStatusRequest body) {
        String status = requiredText(body.status(), "status", 16).toUpperCase(Locale.ROOT);
        if (!Set.of("ACK", "RESOLVED").contains(status)) {
            throw AppException.badRequest("Trạng thái chỉ được chuyển sang ACK hoặc RESOLVED.");
        }
        String note = optionalText(body.note(), "note", 2000);
        if ("RESOLVED".equals(status) && note == null) {
            throw AppException.badRequest("Cần ghi chú xử lý khi giải quyết cảnh báo.");
        }
        return transactions.execute(actorId, "Cập nhật trạng thái cảnh báo", () -> {
            if (tv5Dao.changeAlert(alertId, status, actorId, note) == 0) {
                throw AppException.conflict("Cảnh báo không tồn tại hoặc trạng thái đã thay đổi. Hãy tải lại.");
            }
            return Map.of("status", status);
        });
    }

    public Map<String, Object> changeRecommendation(
            UUID actorId, UUID recommendationId, Tv5RecommendationStatusRequest body) {
        String status = requiredText(body.status(), "status", 16).toUpperCase(Locale.ROOT);
        if (!Set.of("ACCEPTED", "REJECTED", "DONE").contains(status)) {
            throw AppException.badRequest("Quyết định khuyến nghị không hợp lệ.");
        }
        return transactions.execute(actorId, "Cập nhật khuyến nghị cảnh báo", () -> {
            if (tv5Dao.changeRecommendation(recommendationId, status, actorId) == 0) {
                throw AppException.conflict("Khuyến nghị không tồn tại hoặc trạng thái đã thay đổi. Hãy tải lại.");
            }
            return Map.of("status", status);
        });
    }

    public Map<String, Object> evaluate(UUID actorId, Object value) {
        OffsetDateTime at = parseDateTime(value);
        return transactions.execute(actorId, "Đánh giá luật cảnh báo", () -> {
            tv5Dao.lockAlertEvaluation();
            Integer count = tv5Dao.evaluateAlertRules(at);
            return Map.of("created", count == null ? 0 : count, "alerts", tv5Dao.evaluatedAlerts());
        });
    }

    public Map<String, Object> evaluateScheduled() {
        return evaluate(null, null);
    }

    private static Tv5AlertRule rule(Tv5AlertRuleRequest body) {
        String code = requiredText(body.code(), "code", 32).toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_-]{1,32}")) {
            throw AppException.badRequest("Mã luật chỉ được gồm chữ in hoa, số, gạch dưới hoặc gạch ngang.");
        }
        String name = requiredText(body.name(), "name", 255);
        String source = requiredText(body.source(), "source", 16).toUpperCase(Locale.ROOT);
        String condition = requiredText(body.condition(), "condition", 16).toUpperCase(Locale.ROOT);
        String severity = requiredText(body.severity(), "severity", 8).toUpperCase(Locale.ROOT);
        if (!SOURCES.contains(source) || !CONDITIONS.get(source).contains(condition)
                || !SEVERITIES.contains(severity)) {
            throw AppException.badRequest("Nguồn, điều kiện hoặc mức độ cảnh báo không hợp lệ.");
        }

        String parameter = optionalText(body.parameter(), "parameter", 32);
        if ("SENSOR".equals(source)) {
            if (parameter == null || !SENSOR_PARAMETERS.contains(parameter.toUpperCase(Locale.ROOT))) {
                throw AppException.badRequest("Cần chọn thông số cảm biến hợp lệ.");
            }
            parameter = parameter.toUpperCase(Locale.ROOT);
        } else if (parameter != null) {
            throw AppException.badRequest("Chỉ luật SENSOR có thông số cảm biến.");
        }

        BigDecimal low = optionalDecimal(body.low(), "low");
        BigDecimal high = optionalDecimal(body.high(), "high");
        List<String> classes = classValues(body.classes(), condition);
        if (("LT".equals(condition) && (low == null || high != null))
                || ("GT".equals(condition) && (high == null || low != null))
                || ("OUTSIDE".equals(condition)
                    && (low == null || high == null || low.compareTo(high) >= 0))
                || ("ANOMALY".equals(condition)
                    && (low != null || high != null
                        && (high.compareTo(BigDecimal.ZERO) < 0 || high.compareTo(BigDecimal.ONE) > 0)))
                || (Set.of("CLASS_IN", "OFFLINE").contains(condition) && (low != null || high != null))) {
            throw AppException.badRequest("Ngưỡng cảnh báo không phù hợp với điều kiện đã chọn.");
        }

        int window = optionalInteger(body.windowMinutes(), 60, "windowMinutes");
        int cooldown = optionalInteger(body.cooldownMinutes(), 360, "cooldownMinutes");
        if (window < 1 || window > 10080 || cooldown < 0 || cooldown > 10080) {
            throw AppException.badRequest("Cửa sổ và thời gian chờ phải từ 0 đến 10.080 phút.");
        }
        String category = optionalText(body.category(), "category", 32);
        if (category == null) {
            category = "OTHER";
        }
        category = category.toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(category)) {
            throw AppException.badRequest("Nhóm khuyến nghị không hợp lệ.");
        }
        String recommendation = optionalText(body.recommendation(), "recommendation", 2000);
        UUID plotId = optionalUuid(body.plotId(), "plotId");
        boolean active = body.active() == null || body.active().isNull() || booleanValue(body.active(), "active");
        return new Tv5AlertRule(code, name, source, parameter, condition, low, high, classes,
                window, cooldown, severity, plotId, category, recommendation, active);
    }

    private static List<String> classValues(Object value, String condition) {
        if (!"CLASS_IN".equals(condition)) {
            if (value != null) {
                throw AppException.badRequest("Chỉ điều kiện CLASS_IN có danh sách phân loại.");
            }
            return null;
        }
        if (!(value instanceof List<?> values) || values.isEmpty() || values.size() > 4) {
            throw AppException.badRequest("Chọn ít nhất một phân loại sức khỏe đất.");
        }
        List<String> result = new ArrayList<>();
        for (Object item : values) {
            String code = requiredText(item, "classes", 32).toUpperCase(Locale.ROOT);
            if (!Set.of("VERY_GOOD", "GOOD", "FAIR", "POOR").contains(code) || result.contains(code)) {
                throw AppException.badRequest("Danh sách phân loại sức khỏe đất không hợp lệ.");
            }
            result.add(code);
        }
        return result;
    }

    private static Page page(Map<String, String> filters) {
        int page = parseInteger(filters.get("page"), 1, "page");
        int limit = parseInteger(filters.get("limit"), 20, "limit");
        if (page < 1 || page > 1_000_000 || limit < 1 || limit > 100) {
            throw AppException.badRequest("Phân trang yêu cầu page ≥ 1 và limit từ 1 đến 100.");
        }
        return new Page(page, limit, (long) (page - 1) * limit);
    }

    private static String optionalEnum(String value, Set<String> values, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!values.contains(normalized)) {
            throw AppException.badRequest("Bộ lọc " + field + " không hợp lệ.");
        }
        return normalized;
    }

    private static int parseInteger(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw AppException.badRequest(field + " phải là số nguyên.");
        }
    }

    private static int optionalInteger(BigDecimal value, int fallback, String field) {
        if (value == null) {
            return fallback;
        }
        try {
            return value.intValueExact();
        } catch (ArithmeticException exception) {
            throw AppException.badRequest(field + " phải là số nguyên.");
        }
    }

    private static String requiredText(Object value, String field, int maxLength) {
        String text = optionalText(value, field, maxLength);
        if (text == null) {
            throw AppException.badRequest(field + " không được để trống.");
        }
        return text;
    }

    private static String optionalText(Object value, String field, int maxLength) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        if (!(value instanceof String text) || text.length() > maxLength) {
            throw AppException.badRequest(field + " không hợp lệ.");
        }
        return text.trim();
    }

    private static BigDecimal optionalDecimal(Object value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        try {
            if (value instanceof BigDecimal decimal) {
                return decimal;
            }
            if (value instanceof Number number) {
                return new BigDecimal(number.toString());
            }
            if (value instanceof String text) {
                return new BigDecimal(text);
            }
        } catch (NumberFormatException exception) {
            throw AppException.badRequest(field + " phải là số hợp lệ.");
        }
        throw AppException.badRequest(field + " phải là số.");
    }

    private static UUID optionalUuid(Object value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (IllegalArgumentException exception) {
            throw AppException.badRequest(field + " không hợp lệ.");
        }
    }

    private static boolean booleanValue(tools.jackson.databind.JsonNode value, String field) {
        if (value.isBoolean()) {
            return value.asBoolean();
        }
        throw AppException.badRequest(field + " phải là true hoặc false.");
    }

    private static OffsetDateTime parseDateTime(Object value) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        if (!(value instanceof String text)) {
            throw AppException.badRequest("Thời điểm đánh giá không hợp lệ.");
        }
        try {
            return OffsetDateTime.parse(text);
        } catch (DateTimeParseException exception) {
            throw AppException.badRequest("Thời điểm đánh giá phải có múi giờ ISO-8601.");
        }
    }

    private record Page(int page, int limit, long offset) {
    }
}
