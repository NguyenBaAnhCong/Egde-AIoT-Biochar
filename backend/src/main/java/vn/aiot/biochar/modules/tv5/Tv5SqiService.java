package vn.aiot.biochar.modules.tv5;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.Tv5Dao;

@Service
public class Tv5SqiService {

    private static final Set<String> SOURCES = Set.of("SENSOR", "LAB");
    private static final Set<String> FUNCTIONS =
            Set.of("MORE_IS_BETTER", "LESS_IS_BETTER", "OPTIMUM");
    private static final Set<String> HEALTH_CLASSES = Set.of("VERY_GOOD", "GOOD", "FAIR", "POOR");

    private final Tv5Dao tv5Dao;
    private final UserTransactionService transactions;

    public Tv5SqiService(Tv5Dao tv5Dao, UserTransactionService transactions) {
        this.tv5Dao = tv5Dao;
        this.transactions = transactions;
    }

    public Map<String, Object> configuration() {
        List<Map<String, Object>> definitions = copyRows(tv5Dao.sqiDefinitions());
        Map<UUID, List<Map<String, Object>>> indicators = groupById(tv5Dao.sqiIndicators(), "definition_id");
        Map<UUID, List<Map<String, Object>>> classes = groupById(tv5Dao.sqiClasses(), "definition_id");
        for (Map<String, Object> definition : definitions) {
            UUID id = (UUID) definition.get("definition_id");
            definition.put("indicators", indicators.getOrDefault(id, List.of()));
            definition.put("classes", classes.getOrDefault(id, List.of()));
        }
        return Map.of(
                "definitions", definitions,
                "datasets", tv5Dao.sqiDatasets(),
                "parameters", tv5Dao.parameters(),
                "labels", tv5Dao.soilHealthLabels());
    }

    public List<Map<String, Object>> plots() {
        return tv5Dao.sqiPlots();
    }

    public List<Map<String, Object>> scores(
            String plotId, String definitionId, String from, String to) {
        UUID plot = parseUuid(plotId, "plotId");
        UUID definition = parseUuid(definitionId, "definitionId");
        LocalDate start = parseDate(from, "from");
        LocalDate end = parseDate(to, "to");
        if (end.isBefore(start)) {
            throw AppException.badRequest("Ngày kết thúc phải bằng hoặc sau ngày bắt đầu.");
        }
        return tv5Dao.sqiScores(plot, definition, start, end);
    }

    public Map<String, Object> score(UUID scoreId) {
        List<Map<String, Object>> rows = tv5Dao.sqiScore(scoreId);
        if (rows.isEmpty()) {
            throw AppException.notFound("Không tìm thấy điểm SQI.");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sqi_score_id", rows.getFirst().get("sqi_score_id"));
        result.put("version_code", rows.getFirst().get("version_code"));
        result.put("indicators", rows.stream()
                .filter(row -> row.get("name") != null)
                .map(row -> {
                    Map<String, Object> indicator = new LinkedHashMap<>(row);
                    indicator.remove("sqi_score_id");
                    indicator.remove("version_code");
                    return indicator;
                })
                .toList());
        return result;
    }

    public List<Map<String, Object>> comparison(String definitionId) {
        return tv5Dao.sqiComparison(parseUuid(definitionId, "definitionId"));
    }

    public Map<String, Object> createDefinition(UUID actorId, Map<String, Object> body) {
        String code = requiredText(body.get("code"), "code", 32);
        if (!code.matches("[A-Za-z0-9._-]{1,32}")) {
            throw AppException.badRequest("Mã phiên bản SQI chỉ được gồm chữ, số, dấu chấm, gạch dưới hoặc gạch ngang.");
        }
        String name = requiredText(body.get("name"), "name", 255);
        BigDecimal coverage = requiredDecimal(body.get("coverage"), "coverage");
        if (coverage.compareTo(BigDecimal.ZERO) < 0 || coverage.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw AppException.badRequest("Độ phủ tối thiểu phải nằm trong khoảng 0–100%.");
        }
        String description = optionalText(body.get("description"), "description", 2000);
        List<IndicatorInput> indicators = indicatorInputs(body.get("indicators"));
        List<ClassInput> classes = classInputs(body.get("classes"));
        validateClasses(classes);
        Set<String> knownClasses = new HashSet<>();
        tv5Dao.soilHealthLabels().forEach(label -> knownClasses.add(String.valueOf(label.get("code"))));
        if (classes.stream().anyMatch(item -> !knownClasses.contains(item.code()))) {
            throw AppException.badRequest("Phân loại phải khớp với danh mục nhãn sức khỏe đất.");
        }

        try {
            UUID definitionId = transactions.execute(actorId, "Tạo phiên bản SQI", () -> {
                UUID created = tv5Dao.createSqiDefinition(code, name, coverage, description);
                for (IndicatorInput indicator : indicators) {
                    UUID indicatorId = tv5Dao.createSqiIndicator(
                            created, indicator.parameter(), indicator.source(), indicator.function(),
                            indicator.lower(), indicator.upper(), indicator.optimumLow(), indicator.optimumHigh());
                    tv5Dao.createSqiWeight(created, indicatorId, indicator.weight());
                }
                for (ClassInput item : classes) {
                    tv5Dao.createSqiClass(created, item.code(), item.min(), item.max());
                }
                return created;
            });
            return Map.of("definition_id", definitionId);
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Mã phiên bản SQI đã tồn tại.");
        }
    }

    public Map<String, Object> activate(UUID actorId, UUID definitionId) {
        return transactions.execute(actorId, "Kích hoạt phiên bản SQI", () -> {
            tv5Dao.lockSqiOperations();
            if (!tv5Dao.canActivateSqiDefinition(definitionId)) {
                throw AppException.conflict("Chỉ kích hoạt được phiên bản nháp đã có điểm SQI.");
            }
            tv5Dao.retireActiveSqiDefinitions();
            tv5Dao.activateSqiDefinition(definitionId, actorId);
            return Map.of("status", "ACTIVE");
        });
    }

    public Map<String, Object> calculate(
            UUID actorId, UUID definitionId, UUID datasetId, boolean label, boolean canWriteDataset) {
        if (label && !canWriteDataset) {
            throw AppException.forbidden("Thiếu quyền dataset.write để gán nhãn.");
        }
        return calculateWithinTransaction(actorId, definitionId, datasetId, label);
    }

    public Map<String, Object> calculate(
            UUID actorId, Map<String, Object> body, boolean canWriteDataset) {
        UUID definitionId = parseUuid(String.valueOf(body.get("definition")), "definition");
        UUID datasetId = parseUuid(String.valueOf(body.get("dataset")), "dataset");
        boolean label = body.get("label") == null ? false : requiredBoolean(body.get("label"), "label");
        return calculate(actorId, definitionId, datasetId, label, canWriteDataset);
    }

    public Map<String, Object> calculateScheduled(UUID datasetId) {
        return transactions.execute(null, "Job SQI TV5", () -> {
            tv5Dao.lockSqiOperations();
            Map<String, Object> definition = tv5Dao.sqiDefinitions().stream()
                    .filter(row -> "ACTIVE".equals(row.get("status")))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Chưa có phiên bản SQI ACTIVE."));
            UUID definitionId = (UUID) definition.get("definition_id");
            Map<String, Object> target = tv5Dao.sqiDatasetStatus(definitionId, datasetId);
            if (!"BUILT".equals(target.get("dataset_status"))) {
                throw new IllegalStateException("Job SQI yêu cầu dataset version có trạng thái BUILT.");
            }
            return calculateLocked(definitionId, datasetId, true);
        });
    }

    private Map<String, Object> calculateWithinTransaction(
            UUID actorId, UUID definitionId, UUID datasetId, boolean label) {
        try {
            return transactions.execute(actorId, "Tính chỉ số SQI", () -> {
                tv5Dao.lockSqiOperations();
                Map<String, Object> target = tv5Dao.sqiDatasetStatus(definitionId, datasetId);
                String datasetStatus = String.valueOf(target.get("dataset_status"));
                String definitionStatus = String.valueOf(target.get("definition_status"));
                if (target.isEmpty() || !Set.of("BUILT", "FROZEN").contains(datasetStatus)
                        || "RETIRED".equals(definitionStatus)) {
                    throw AppException.conflict("Cần dataset đã build và phiên bản SQI ACTIVE hoặc DRAFT.");
                }
                if (label && (!"BUILT".equals(datasetStatus) || !"ACTIVE".equals(definitionStatus))) {
                    throw AppException.conflict("Gán nhãn cần dataset BUILT và phiên bản SQI ACTIVE.");
                }
                return calculateLocked(definitionId, datasetId, label);
            });
        } catch (DataAccessException exception) {
            if (hasSqlState(exception, "23P01")) {
                throw AppException.conflict("Phạm vi tính SQI bị trùng với dataset khác trong cùng phiên bản.");
            }
            throw exception;
        }
    }

    private Map<String, Object> calculateLocked(UUID definitionId, UUID datasetId, boolean label) {
        Integer scoreCount = tv5Dao.calculateSqi(definitionId, datasetId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scores", scoreCount == null ? 0 : scoreCount);
        if (label) {
            Integer labelCount = tv5Dao.assignSqiLabels(definitionId, datasetId);
            result.put("labels", labelCount == null ? 0 : labelCount);
        }
        return result;
    }

    private static List<IndicatorInput> indicatorInputs(Object value) {
        List<Map<String, Object>> rows = objectRows(value, "indicators", 1, 50);
        List<IndicatorInput> result = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (Map<String, Object> row : rows) {
            String parameter = requiredText(row.get("parameter_code"), "parameter_code", 32)
                    .toUpperCase(Locale.ROOT);
            String source = requiredText(row.get("source"), "source", 8).toUpperCase(Locale.ROOT);
            String function = requiredText(row.get("scoring_function"), "scoring_function", 32)
                    .toUpperCase(Locale.ROOT);
            BigDecimal lower = requiredDecimal(row.get("lower_limit"), "lower_limit");
            BigDecimal upper = requiredDecimal(row.get("upper_limit"), "upper_limit");
            BigDecimal weight = requiredDecimal(row.get("weight"), "weight");
            BigDecimal optimumLow = optionalDecimal(row.get("optimum_low"), "optimum_low");
            BigDecimal optimumHigh = optionalDecimal(row.get("optimum_high"), "optimum_high");
            if (!SOURCES.contains(source) || !FUNCTIONS.contains(function)
                    || lower.compareTo(upper) >= 0
                    || weight.compareTo(BigDecimal.valueOf(0.0001)) < 0
                    || weight.compareTo(BigDecimal.ONE) > 0
                    || !codes.add(parameter)) {
                throw AppException.badRequest("Kiểm tra nguồn, cách chấm, giới hạn, trọng số và chỉ tiêu bị trùng.");
            }
            if ("OPTIMUM".equals(function)
                    && (optimumLow == null || optimumHigh == null
                    || optimumLow.compareTo(lower) < 0 || optimumLow.compareTo(optimumHigh) > 0
                    || optimumHigh.compareTo(upper) > 0)) {
                throw AppException.badRequest("Khoảng tối ưu phải nằm trong giới hạn của chỉ tiêu.");
            }
            if (!"OPTIMUM".equals(function) && (optimumLow != null || optimumHigh != null)) {
                throw AppException.badRequest("Khoảng tối ưu chỉ dùng với cách chấm OPTIMUM.");
            }
            result.add(new IndicatorInput(
                    parameter, source, function, lower, upper, optimumLow, optimumHigh, weight));
        }
        return result;
    }

    private static List<ClassInput> classInputs(Object value) {
        List<Map<String, Object>> rows = objectRows(value, "classes", 1, 20);
        List<ClassInput> result = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (Map<String, Object> row : rows) {
            String code = requiredText(row.get("class_code"), "class_code", 32).toUpperCase(Locale.ROOT);
            BigDecimal min = requiredDecimal(row.get("min_value"), "min_value");
            BigDecimal max = requiredDecimal(row.get("max_value"), "max_value");
            if (!HEALTH_CLASSES.contains(code) || !codes.add(code)
                    || min.compareTo(BigDecimal.ZERO) < 0
                    || max.compareTo(BigDecimal.valueOf(1.0001)) > 0
                    || min.compareTo(max) >= 0) {
                throw AppException.badRequest("Kiểm tra mã phân loại và khoảng điểm từ 0 đến 1.");
            }
            result.add(new ClassInput(code, min, max));
        }
        return result;
    }

    private static void validateClasses(List<ClassInput> classes) {
        List<ClassInput> ordered = classes.stream().sorted((left, right) -> left.min().compareTo(right.min())).toList();
        if (ordered.getFirst().min().compareTo(BigDecimal.ZERO) != 0
                || ordered.getLast().max().compareTo(BigDecimal.valueOf(1.0001)) != 0) {
            throw AppException.badRequest("Các lớp SQI phải phủ liên tục từ 0 đến cận trên 1.0001.");
        }
        for (int i = 1; i < ordered.size(); i++) {
            if (ordered.get(i - 1).max().compareTo(ordered.get(i).min()) != 0) {
                throw AppException.badRequest("Các lớp SQI không được có khoảng trống hoặc chồng lấn.");
            }
        }
    }

    private static List<Map<String, Object>> objectRows(Object value, String field, int min, int max) {
        if (!(value instanceof List<?> values) || values.size() < min || values.size() > max) {
            throw AppException.badRequest(field + " phải là danh sách có từ " + min + " đến " + max + " mục.");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : values) {
            if (!(item instanceof Map<?, ?> map)) {
                throw AppException.badRequest(field + " chứa mục không hợp lệ.");
            }
            Map<String, Object> row = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() instanceof String key) {
                    row.put(key, entry.getValue());
                }
            }
            result.add(row);
        }
        return result;
    }

    private static Map<UUID, List<Map<String, Object>>> groupById(
            List<Map<String, Object>> rows, String key) {
        Map<UUID, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            UUID id = (UUID) row.get(key);
            Map<String, Object> copy = new LinkedHashMap<>(row);
            copy.remove(key);
            result.computeIfAbsent(id, ignored -> new ArrayList<>()).add(copy);
        }
        return result;
    }

    private static List<Map<String, Object>> copyRows(List<Map<String, Object>> rows) {
        return rows.stream().map(LinkedHashMap<String, Object>::new).map(row -> (Map<String, Object>) row).toList();
    }

    private static UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw AppException.badRequest(field + " không hợp lệ.");
        }
    }

    private static LocalDate parseDate(String value, String field) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw AppException.badRequest(field + " phải theo định dạng YYYY-MM-DD.");
        }
    }

    private static String requiredText(Object value, String field, int maxLength) {
        if (!(value instanceof String text) || text.isBlank() || text.length() > maxLength) {
            throw AppException.badRequest(field + " không được để trống và tối đa " + maxLength + " ký tự.");
        }
        return text.trim();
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

    private static BigDecimal requiredDecimal(Object value, String field) {
        BigDecimal result = optionalDecimal(value, field);
        if (result == null) {
            throw AppException.badRequest(field + " phải là số.");
        }
        return result;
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
            throw AppException.badRequest(field + " phải là số hữu hạn.");
        }
        throw AppException.badRequest(field + " phải là số.");
    }

    private static boolean requiredBoolean(Object value, String field) {
        if (value instanceof Boolean result) {
            return result;
        }
        throw AppException.badRequest(field + " phải là true hoặc false.");
    }

    private static boolean hasSqlState(Throwable error, String state) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException && state.equals(sqlException.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private record IndicatorInput(
            String parameter, String source, String function, BigDecimal lower, BigDecimal upper,
            BigDecimal optimumLow, BigDecimal optimumHigh, BigDecimal weight) {
    }

    private record ClassInput(String code, BigDecimal min, BigDecimal max) {
    }
}
