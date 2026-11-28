package vn.aiot.biochar.modules.dataquality;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.DataQualityDao;

@Service
public class DataQualityService {

    private static final Set<String> RULE_TARGETS = Set.of("SENSOR_READING");
    private static final Set<String> RULE_TYPES = Set.of("RANGE", "RATE_OF_CHANGE");
    private static final Set<String> RULE_PARAMETERS =
            Set.of("PH", "EC", "MOISTURE", "SOIL_TEMP", "N", "P", "K");
    private static final Set<String> SEVERITIES = Set.of("WARN", "ERROR");
    private static final Set<String> ISSUE_TYPES = Set.of(
            "OUT_OF_RANGE", "SPIKE", "FLATLINE", "MISSING", "DUPLICATE",
            "INVALID_TIMESTAMP", "SENSOR_FAULT", "LAB_MISMATCH", "OTHER");
    private static final Set<String> ISSUE_STATUSES = Set.of("OPEN", "CONFIRMED", "CORRECTED", "IGNORED");
    private static final Set<String> CORRECTION_FIELDS =
            Set.of("ph", "ec", "soil_moisture", "soil_temperature", "n", "p", "k");
    private static final Pattern INTERVAL_PATTERN =
            Pattern.compile("^(\\d{1,4})\\s*(minute|minutes|hour|hours|day|days)$", Pattern.CASE_INSENSITIVE);
    private final DataQualityDao dataQualityDao;
    private final UserTransactionService transactions;

    public DataQualityService(DataQualityDao dataQualityDao, UserTransactionService transactions) {
        this.dataQualityDao = dataQualityDao;
        this.transactions = transactions;
    }

    public record PageResult(List<Map<String, Object>> rows, int page, int limit, long total) {
    }

    public List<Map<String, Object>> rules() {
        return dataQualityDao.rules();
    }

    public Map<String, Object> createRule(UUID actorId, Map<String, Object> body) {
        RuleValues rule = ruleValues(body, null, true);
        return transactions.execute(actorId, "Tạo quy tắc QC", () -> dataQualityDao.createRule(
                rule.ruleCode(), rule.name(), rule.target(), rule.ruleType(), rule.parameterCode(),
                rule.minValue(), rule.maxValue(), rule.maxDelta(), rule.windowMinutes(),
                rule.severity(), rule.active(), rule.description()));
    }

    public Map<String, Object> updateRule(UUID actorId, UUID ruleId, Map<String, Object> body) {
        return transactions.execute(actorId, "Cập nhật quy tắc QC", () -> {
            Map<String, Object> current = findRule(ruleId);
            RuleValues rule = ruleValues(body, current, false);
            dataQualityDao.updateRule(ruleId, rule.name(), rule.minValue(), rule.maxValue(), rule.maxDelta(),
                    rule.windowMinutes(), rule.severity(), rule.active(), rule.description());
            return findRule(ruleId);
        });
    }

    public Map<String, Object> runChecks(UUID actorId, Map<String, Object> body) {
        OffsetDateTime from = parseDate(body.get("from"), "from");
        OffsetDateTime to = parseDate(body.get("to"), "to");
        if (!to.isAfter(from)) {
            throw AppException.badRequest("to phải sau from");
        }
        String maxDelay = normalizeInterval(body.get("max_delay"));
        return transactions.execute(actorId, "Chạy QC sensor", () -> {
            UUID checkId = dataQualityDao.runSensorChecks(from, to, maxDelay, actorId);
            if (checkId == null) {
                throw new IllegalStateException("Hàm QC không trả về mã lần chạy");
            }
            return dataQualityDao.check(checkId);
        });
    }

    public List<Map<String, Object>> checks() {
        return dataQualityDao.checks();
    }

    public PageResult issues(Map<String, String> filters) {
        Page page = page(filters);
        String type = optionalEnum(filters.get("type"), ISSUE_TYPES, "type");
        String status = optionalEnum(filters.get("status"), ISSUE_STATUSES, "status");
        UUID sensorId = optionalUuid(filters.get("sensor_id"), "sensor_id");
        UUID plotId = optionalUuid(filters.get("plot_id"), "plot_id");
        OffsetDateTime from = optionalDate(filters.get("from"), "from");
        OffsetDateTime to = optionalDate(filters.get("to"), "to");
        if (from != null && to != null && !to.isAfter(from)) {
            throw AppException.badRequest("to phải sau from");
        }

        Long total = dataQualityDao.countIssues(type, status, sensorId, plotId, from, to);
        List<Map<String, Object>> rows =
                dataQualityDao.issues(type, status, sensorId, plotId, from, to, page.limit(), page.offset());
        return new PageResult(rows, page.page(), page.limit(), total == null ? 0 : total);
    }

    public Map<String, Object> issueAction(
            UUID actorId, long issueId, String action, Map<String, Object> body) {
        String nextStatus = switch (action) {
            case "confirm" -> "CONFIRMED";
            case "ignore" -> "IGNORED";
            case "correct" -> "CORRECTED";
            default -> throw AppException.badRequest("Thao tác issue không hợp lệ");
        };
        String reason = optionalText(body.get("reason"), "reason", 500);
        if (action.equals("correct") && (reason == null || reason.isBlank())) {
            throw AppException.badRequest("Cần lý do chỉnh sửa dữ liệu");
        }

        return transactions.execute(actorId, reason == null ? "Xử lý issue QC" : reason, () -> {
            Map<String, Object> issue = findIssue(issueId);
            if (!"OPEN".equals(issue.get("status"))) {
                throw AppException.conflict("Issue đã được xử lý");
            }
            if (action.equals("correct")) {
                correctReading(issue, body);
            }

            List<Map<String, Object>> updated = dataQualityDao.updateIssueStatus(nextStatus, actorId, issueId);
            if (updated.isEmpty()) {
                throw AppException.conflict("Issue đã được xử lý");
            }
            dataQualityDao.auditIssue(issueId, reason == null ? "Issue " + action : reason,
                    issue.get("status"), nextStatus, actorId, actorId == null ? "SYSTEM" : "USER");
            return findIssue(issueId);
        });
    }

    public PageResult audit(Map<String, String> filters) {
        Page page = page(filters);
        String sourceTable = optionalText(filters.get("source_table"), "source_table", 64);
        String recordId = optionalText(filters.get("record_id"), "record_id", 64);
        Long total = dataQualityDao.countAudit(sourceTable, recordId);
        List<Map<String, Object>> rows = dataQualityDao.audit(sourceTable, recordId, page.limit(), page.offset());
        return new PageResult(rows, page.page(), page.limit(), total == null ? 0 : total);
    }

    public Map<String, Object> stats(OffsetDateTime from, OffsetDateTime to) {
        if ((from == null) != (to == null)) {
            throw AppException.badRequest("Hãy chọn cả ngày bắt đầu và ngày kết thúc");
        }
        if (from == null) {
            Map<String, Object> range = dataQualityDao.readingRange();
            from = asOffsetDateTime(range.get("from_at"));
            to = asOffsetDateTime(range.get("to_at"));
            if (from == null || to == null) {
                to = OffsetDateTime.now(ZoneOffset.UTC);
                from = to.minusDays(1);
            } else if (!to.isAfter(from)) {
                to = from.plusSeconds(1);
            }
        }
        if (!to.isAfter(from)) {
            throw AppException.badRequest("to phải sau from");
        }
        Map<String, Object> summary = dataQualityDao.stats(from, to);
        List<Map<String, Object>> daily = dataQualityDao.dailyStats(from, to);
        return Map.of("from", from, "to", to, "summary", summary, "daily", daily);
    }

    public List<Map<String, Object>> kpis() {
        return dataQualityDao.kpis();
    }

    private void correctReading(Map<String, Object> issue, Map<String, Object> body) {
        if (!"iot.sensor_readings".equals(issue.get("source_table"))
                || issue.get("source_record_id") == null
                || issue.get("observed_at") == null
                || "INVALID_TIMESTAMP".equals(issue.get("issue_type"))) {
            throw AppException.badRequest("Issue này không tham chiếu sensor reading có thể sửa");
        }
        Object valuesObject = body.get("values");
        if (!(valuesObject instanceof Map<?, ?> values)) {
            throw AppException.badRequest("Cần gửi các giá trị sensor cần chỉnh sửa");
        }
        for (Object key : values.keySet()) {
            if (!(key instanceof String field) || !CORRECTION_FIELDS.contains(field)) {
                throw AppException.badRequest("Chỉ cho phép sửa pH, EC, độ ẩm, nhiệt độ, N, P và K");
            }
        }
        BigDecimal[] corrected = new BigDecimal[7];
        String[] fields = {"ph", "ec", "soil_moisture", "soil_temperature", "n", "p", "k"};
        boolean hasValue = false;
        for (int i = 0; i < fields.length; i++) {
            if (values.containsKey(fields[i]) && values.get(fields[i]) != null) {
                corrected[i] = decimal(values.get(fields[i]), fields[i], true);
                hasValue = true;
            }
        }
        if (!hasValue) {
            throw AppException.badRequest("Cần ít nhất một giá trị sửa hợp lệ");
        }
        long readingId;
        try {
            readingId = Long.parseLong(String.valueOf(issue.get("source_record_id")));
        } catch (NumberFormatException exception) {
            throw AppException.badRequest("Mã sensor reading không hợp lệ");
        }
        OffsetDateTime observedAt = asOffsetDateTime(issue.get("observed_at"));
        int changed = dataQualityDao.correctReading(corrected, readingId, observedAt);
        if (changed == 0) {
            throw AppException.notFound("Sensor reading không còn tồn tại");
        }
    }

    private Map<String, Object> findRule(UUID ruleId) {
        List<Map<String, Object>> rows = dataQualityDao.rule(ruleId);
        if (rows.isEmpty()) {
            throw AppException.notFound("Không tìm thấy QC rule");
        }
        return rows.getFirst();
    }

    private Map<String, Object> findIssue(long issueId) {
        List<Map<String, Object>> rows = dataQualityDao.issue(issueId);
        if (rows.isEmpty()) {
            throw AppException.notFound("Không tìm thấy issue");
        }
        return rows.getFirst();
    }

    private RuleValues ruleValues(
            Map<String, Object> body, Map<String, Object> current, boolean creating) {
        String ruleCode = creating
                ? requiredText(body.get("rule_code"), "rule_code", 32).toUpperCase(Locale.ROOT)
                : String.valueOf(current.get("rule_code"));
        if (creating && !ruleCode.matches("[A-Z0-9_]{1,32}")) {
            throw AppException.badRequest("rule_code chỉ gồm chữ in hoa, số và dấu gạch dưới");
        }
        String name = requiredText(value(body, current, "name", creating ? null : current.get("name")),
                "name", 255);
        String target = creating
                ? optionalText(body.get("target"), "target", 32)
                : String.valueOf(current.get("target"));
        if (target == null) {
            target = "SENSOR_READING";
        }
        target = target.toUpperCase(Locale.ROOT);
        String ruleType = creating
                ? requiredText(body.get("rule_type"), "rule_type", 32).toUpperCase(Locale.ROOT)
                : String.valueOf(current.get("rule_type"));
        String parameterCode = creating
                ? optionalText(body.get("parameter_code"), "parameter_code", 32)
                : (String) current.get("parameter_code");
        if (parameterCode != null) {
            parameterCode = parameterCode.toUpperCase(Locale.ROOT);
        }
        BigDecimal minValue = decimalValue(body, current, "min_value", creating);
        BigDecimal maxValue = decimalValue(body, current, "max_value", creating);
        BigDecimal maxDelta = decimalValue(body, current, "max_delta", creating);
        Integer windowMinutes = integerValue(body, current, "window_minutes", creating);
        String severity = creating
                ? optionalText(body.get("severity"), "severity", 8)
                : String.valueOf(value(body, current, "severity", current.get("severity")));
        if (severity == null) {
            severity = "ERROR";
        }
        severity = severity.toUpperCase(Locale.ROOT);
        Object activeValue = value(body, current, "is_active", creating ? Boolean.TRUE : current.get("is_active"));
        if (!(activeValue instanceof Boolean active)) {
            throw AppException.badRequest("is_active phải là true hoặc false");
        }
        String description = optionalText(value(body, current, "description", current == null ? null : current.get("description")),
                "description", 2000);

        if (!RULE_TARGETS.contains(target)) {
            throw AppException.badRequest("target không hợp lệ");
        }
        if (!RULE_TYPES.contains(ruleType)) {
            throw AppException.badRequest("rule_type không hợp lệ");
        }
        if (!SEVERITIES.contains(severity)) {
            throw AppException.badRequest("severity chỉ nhận WARN hoặc ERROR");
        }
        if (("RANGE".equals(ruleType) || "RATE_OF_CHANGE".equals(ruleType))
                && (parameterCode == null || parameterCode.isBlank())) {
            throw AppException.badRequest("Quy tắc này cần parameter_code");
        }
        if (parameterCode != null && !RULE_PARAMETERS.contains(parameterCode)) {
            throw AppException.badRequest("parameter_code không được hỗ trợ cho sensor QC");
        }
        if ("RANGE".equals(ruleType)
                && (minValue == null || maxValue == null || minValue.compareTo(maxValue) > 0)) {
            throw AppException.badRequest("Quy tắc RANGE cần min_value <= max_value");
        }
        if ("RATE_OF_CHANGE".equals(ruleType) && (maxDelta == null || maxDelta.signum() <= 0)) {
            throw AppException.badRequest("Quy tắc RATE_OF_CHANGE cần max_delta dương");
        }
        return new RuleValues(ruleCode, name, target, ruleType, parameterCode,
                minValue, maxValue, maxDelta, windowMinutes, severity, active, description);
    }

    private Page page(Map<String, String> filters) {
        int page = parseInteger(filters.get("page"), 1, "page");
        int limit = parseInteger(filters.get("limit"), 10, "limit");
        if (page < 1 || limit < 1 || limit > 100) {
            throw AppException.badRequest("Phân trang yêu cầu page >= 1 và limit trong khoảng 1 đến 100");
        }
        return new Page(page, limit, (long) (page - 1) * limit);
    }

    private int parseInteger(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw AppException.badRequest(field + " phải là số nguyên");
        }
    }

    private String optionalEnum(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw AppException.badRequest(field + " không hợp lệ");
        }
        return normalized;
    }

    private UUID optionalUuid(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw AppException.badRequest(field + " không hợp lệ");
        }
    }

    private OffsetDateTime optionalDate(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return parseDate(value, field);
    }

    private OffsetDateTime parseDate(Object value, String field) {
        if (value instanceof OffsetDateTime date) {
            return date;
        }
        if (value == null || String.valueOf(value).isBlank()) {
            throw AppException.badRequest(field + " không hợp lệ");
        }
        String text = String.valueOf(value);
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay().atOffset(ZoneOffset.UTC);
            }
            return OffsetDateTime.parse(text);
        } catch (RuntimeException exception) {
            throw AppException.badRequest(field + " không hợp lệ");
        }
    }

    private OffsetDateTime asOffsetDateTime(Object value) {
        if (value instanceof OffsetDateTime date) {
            return date;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().atOffset(ZoneOffset.UTC);
        }
        return null;
    }

    private String normalizeInterval(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return "7 days";
        }
        String candidate = String.valueOf(value).trim();
        Matcher matcher = INTERVAL_PATTERN.matcher(candidate);
        if (!matcher.matches()) {
            throw AppException.badRequest("max_delay phải có dạng số phút, giờ hoặc ngày");
        }
        int amount;
        try {
            amount = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException exception) {
            throw AppException.badRequest("max_delay không hợp lệ");
        }
        String unit = matcher.group(2).toLowerCase(Locale.ROOT);
        int max = unit.startsWith("day") ? 365 : unit.startsWith("hour") ? 24 * 365 : 60 * 24 * 365;
        if (amount < 1 || amount > max) {
            throw AppException.badRequest("max_delay nằm ngoài giới hạn cho phép");
        }
        return amount + " " + unit;
    }

    private String requiredText(Object value, String field, int maxLength) {
        String text = optionalText(value, field, maxLength);
        if (text == null || text.isBlank()) {
            throw AppException.badRequest(field + " là trường bắt buộc");
        }
        return text;
    }

    private String optionalText(Object value, String field, int maxLength) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        if (text.length() > maxLength) {
            throw AppException.badRequest(field + " vượt quá " + maxLength + " ký tự");
        }
        return text.isEmpty() ? null : text;
    }

    private Object value(Map<String, Object> body, Map<String, Object> current, String key, Object fallback) {
        return body.containsKey(key) ? body.get(key) : fallback;
    }

    private BigDecimal decimalValue(Map<String, Object> body, Map<String, Object> current, String key, boolean creating) {
        Object raw = value(body, current, key, creating ? null : current.get(key));
        return raw == null ? null : decimal(raw, key, true);
    }

    private BigDecimal decimal(Object value, String field, boolean required) {
        if (value == null) {
            if (required) {
                throw AppException.badRequest(field + " là trường bắt buộc");
            }
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException exception) {
            throw AppException.badRequest(field + " phải là số hữu hạn");
        }
    }

    private Integer integerValue(Map<String, Object> body, Map<String, Object> current, String key, boolean creating) {
        Object raw = value(body, current, key, creating ? null : current.get(key));
        if (raw == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(raw)).intValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw AppException.badRequest(key + " phải là số nguyên");
        }
    }

    private record RuleValues(
            String ruleCode,
            String name,
            String target,
            String ruleType,
            String parameterCode,
            BigDecimal minValue,
            BigDecimal maxValue,
            BigDecimal maxDelta,
            Integer windowMinutes,
            String severity,
            boolean active,
            String description) {
    }

    private record Page(int page, int limit, long offset) {
    }
}
