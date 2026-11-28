package vn.aiot.biochar.modules.dataset;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.DatasetDao;

@Service
public class DatasetService {

    private static final Set<String> PURPOSES =
            Set.of("REFERENCE", "TRAINING", "EVALUATION", "FIELD_TEST");
    private static final Set<String> AGGREGATIONS = Set.of("RAW", "HOURLY", "DAILY");
    private static final Set<String> SPLIT_STRATEGIES =
            Set.of("RANDOM", "BY_PLOT", "BY_TIME", "BY_BLOCK");
    private static final Set<String> SPLITS = Set.of("TRAIN", "VAL", "TEST");
    private final DatasetDao datasetDao;
    private final UserTransactionService transactions;

    public DatasetService(DatasetDao datasetDao, UserTransactionService transactions) {
        this.datasetDao = datasetDao;
        this.transactions = transactions;
    }

    public record PageResult(List<Map<String, Object>> rows, int page, int limit, long total) {
    }

    public PageResult list(Map<String, String> filters) {
        Page page = page(filters);
        String query = optionalText(filters.get("q"), "q", 255);
        String purpose = optionalEnum(filters.get("purpose"), PURPOSES, "purpose");
        Long total = datasetDao.countDatasets(query, purpose);
        List<Map<String, Object>> rows = datasetDao.datasets(query, purpose, page.limit(), page.offset());
        return new PageResult(rows, page.page(), page.limit(), total == null ? 0 : total);
    }

    public Map<String, Object> get(UUID datasetId) {
        List<Map<String, Object>> rows = datasetDao.dataset(datasetId);
        if (rows.isEmpty()) {
            throw AppException.notFound("Không tìm thấy dataset");
        }
        return rows.getFirst();
    }

    public Map<String, Object> create(UUID actorId, Map<String, Object> body) {
        String code = requiredText(body.get("dataset_code"), "dataset_code", 32).toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9_-]{0,31}")) {
            throw AppException.badRequest("dataset_code không đúng định dạng");
        }
        String name = requiredText(body.get("name"), "name", 255);
        String purpose = optionalEnum(text(body.get("purpose")), PURPOSES, "purpose");
        if (purpose == null) {
            purpose = "REFERENCE";
        }
        UUID siteId = optionalUuid(body.get("site_id"), "site_id");
        UUID experimentId = optionalUuid(body.get("experiment_id"), "experiment_id");
        int minimum = optionalInteger(body.get("min_valid_observations"), 10000, "min_valid_observations");
        if (minimum < 1 || minimum > 10_000_000) {
            throw AppException.badRequest("min_valid_observations phải từ 1 đến 10.000.000");
        }
        String description = optionalText(body.get("description"), "description", 4000);
        String finalPurpose = purpose;
        return transactions.execute(actorId, "Tạo dataset", () -> datasetDao.createDataset(
                code, name, finalPurpose, siteId, experimentId, actorId, minimum, description));
    }

    public List<Map<String, Object>> versions(UUID datasetId) {
        get(datasetId);
        return datasetDao.versions(datasetId);
    }

    public Map<String, Object> createVersion(UUID actorId, UUID datasetId, Map<String, Object> body) {
        OffsetDateTime from = parseDate(body.get("time_from"), "time_from");
        OffsetDateTime to = parseDate(body.get("time_to"), "time_to");
        if (!to.isAfter(from)) {
            throw AppException.badRequest("time_to phải sau time_from");
        }
        String aggregation = optionalEnum(text(body.get("aggregation")), AGGREGATIONS, "aggregation");
        if (aggregation == null) {
            aggregation = "RAW";
        }
        String splitStrategy = optionalEnum(text(body.get("split_strategy")), SPLIT_STRATEGIES, "split_strategy");
        if (splitStrategy == null) {
            splitStrategy = "BY_TIME";
        }
        Map<String, BigDecimal> ratios = splitRatios(body.get("split_ratio"));
        int seed = optionalInteger(body.get("random_seed"), 42, "random_seed");
        String notes = optionalText(body.get("notes"), "notes", 2000);
        String finalAggregation = aggregation;
        String finalSplitStrategy = splitStrategy;
        String ratioJson = ratioJson(ratios);

        return transactions.execute(actorId, "Tạo phiên bản dataset", () -> {
            List<Map<String, Object>> datasets = datasetDao.lockDataset(datasetId);
            if (datasets.isEmpty()) {
                throw AppException.notFound("Không tìm thấy dataset");
            }
            Integer nextVersion = datasetDao.nextVersion(datasetId);
            return datasetDao.createVersion(datasetId, nextVersion, from, to, finalAggregation,
                    finalSplitStrategy, ratioJson, seed, actorId, notes);
        });
    }

    public Map<String, Object> readiness(UUID versionId) {
        List<Map<String, Object>> rows = datasetDao.readiness(versionId);
        if (rows.isEmpty()) {
            throw AppException.notFound("Không tìm thấy dataset version");
        }
        return rows.getFirst();
    }

    public Map<String, Object> build(UUID actorId, UUID versionId) {
        return transactions.execute(actorId, "Xây dựng dataset version", () -> {
            Map<String, Object> current = readiness(versionId);
            if ("FROZEN".equals(current.get("status"))) {
                throw AppException.conflict("Dataset version đã FROZEN");
            }
            Integer built = datasetDao.buildVersion(versionId);
            Map<String, Object> result = readiness(versionId);
            result.put("records", built == null ? 0 : built);
            return result;
        });
    }

    public Map<String, Object> freeze(UUID actorId, UUID versionId) {
        return transactions.execute(actorId, "Đóng băng dataset version", () -> {
            Map<String, Object> current = readiness(versionId);
            if (!"BUILT".equals(current.get("status"))) {
                throw AppException.conflict("Chỉ có thể đóng băng dataset version đã BUILD");
            }
            if (!Boolean.TRUE.equals(current.get("meets_min_observations"))) {
                throw AppException.conflict("Dataset chưa đạt số quan sát hợp lệ tối thiểu");
            }
            if (number(current.get("leaking_groups")) > 0) {
                throw AppException.conflict("Dataset còn nhóm bị rò rỉ giữa các tập");
            }
            String checksum = datasetDao.freezeVersion(versionId);
            Map<String, Object> result = readiness(versionId);
            result.put("checksum", checksum);
            return result;
        });
    }

    public List<Map<String, Object>> labels() {
        return datasetDao.labels();
    }

    public List<Map<String, Object>> distribution(UUID versionId) {
        readiness(versionId);
        return datasetDao.distribution(versionId);
    }

    public PageResult records(UUID versionId, Map<String, String> filters) {
        readiness(versionId);
        Page page = page(filters);
        String split = optionalEnum(filters.get("split"), SPLITS, "split");
        Boolean valid = optionalBoolean(filters.get("valid"), "valid");
        Boolean labeled = optionalBoolean(filters.get("labeled"), "labeled");
        Long total = datasetDao.countRecords(versionId, split, valid, labeled);
        List<Map<String, Object>> rows =
                datasetDao.records(versionId, split, valid, labeled, page.limit(), page.offset());
        return new PageResult(rows, page.page(), page.limit(), total == null ? 0 : total);
    }

    public Map<String, Object> labelRecord(
            UUID actorId, UUID versionId, UUID recordId, Map<String, Object> body) {
        UUID labelId = requiredUuid(body.get("label_id"), "label_id");
        String labelSource = "EXPERT";
        return transactions.execute(actorId, "Gán nhãn dataset", () -> {
            Map<String, Object> version = readiness(versionId);
            if ("FROZEN".equals(version.get("status"))) {
                throw AppException.conflict("Dataset version đã FROZEN");
            }
            List<Map<String, Object>> labels = datasetDao.label(labelId);
            if (labels.isEmpty()) {
                throw AppException.notFound("Không tìm thấy nhãn");
            }
            Map<String, Object> record = findRecord(versionId, recordId);
            if (!Boolean.TRUE.equals(record.get("valid_flag"))) {
                throw AppException.conflict("Không thể gán nhãn cho bản ghi không hợp lệ");
            }
            if ("EXPERT".equals(record.get("label_source"))
                    && !labelId.equals(record.get("label_id"))) {
                throw AppException.conflict("Nhãn chuyên gia đã được khóa");
            }
            int changed = datasetDao.assignLabel(labelId, labelSource, versionId, recordId);
            if (changed == 0) {
                throw AppException.notFound("Không tìm thấy dataset record");
            }
            datasetDao.refreshLabeledCount(versionId);
            datasetDao.auditLabel(version.get("dataset_id"), recordId, record.get("label_id"),
                    record.get("label_source"), labelId, labelSource, actorId);
            return findRecord(versionId, recordId);
        });
    }

    public byte[] exportCsv(UUID versionId) {
        Map<String, Object> version = readiness(versionId);
        if (!"FROZEN".equals(version.get("status"))) {
            throw AppException.conflict("Chỉ có thể xuất dataset version đã FROZEN");
        }
        if (!Boolean.TRUE.equals(version.get("meets_min_observations"))
                || number(version.get("leaking_groups")) > 0) {
            throw AppException.conflict("Dataset version không đạt readiness");
        }
        List<Map<String, Object>> rows = datasetDao.exportRecords(versionId);
        String[] columns = {
                "record_id", "observed_at", "site_id", "plot_id", "treatment_id",
                "soil_type", "biochar_dose_kg_m2", "crop_season_id", "growth_stage_id",
                "ph", "ec", "soil_moisture", "soil_temperature", "n", "p", "k",
                "sensor_payload", "lab_payload", "label_id", "label_source", "split"
        };
        StringBuilder csv = new StringBuilder("\uFEFF");
        appendCsvRow(csv, List.of(columns));
        for (Map<String, Object> row : rows) {
            List<Object> values = new ArrayList<>(columns.length);
            for (String column : columns) {
                values.add(row.get(column));
            }
            appendCsvRow(csv, values);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private Map<String, Object> findRecord(UUID versionId, UUID recordId) {
        List<Map<String, Object>> rows = datasetDao.record(versionId, recordId);
        if (rows.isEmpty()) {
            throw AppException.notFound("Không tìm thấy dataset record");
        }
        return rows.getFirst();
    }

    private Page page(Map<String, String> filters) {
        int page = parseInteger(filters.get("page"), 1, "page");
        int limit = parseInteger(filters.get("limit"), 20, "limit");
        if (page < 1 || limit < 1 || limit > 100) {
            throw AppException.badRequest("Phân trang yêu cầu page >= 1 và limit trong khoảng 1 đến 100");
        }
        return new Page(page, limit, (long) (page - 1) * limit);
    }

    private Map<String, BigDecimal> splitRatios(Object value) {
        Map<String, BigDecimal> ratios = new java.util.LinkedHashMap<>();
        ratios.put("TRAIN", new BigDecimal("0.70"));
        ratios.put("VAL", new BigDecimal("0.15"));
        ratios.put("TEST", new BigDecimal("0.15"));
        if (value == null) {
            return ratios;
        }
        if (!(value instanceof Map<?, ?> input)) {
            throw AppException.badRequest("split_ratio phải là đối tượng JSON");
        }
        for (Map.Entry<?, ?> entry : input.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw AppException.badRequest("split_ratio có khóa không hợp lệ");
            }
            String split = key.toUpperCase(Locale.ROOT);
            if (!SPLITS.contains(split)) {
                throw AppException.badRequest("split_ratio chỉ nhận TRAIN, VAL và TEST");
            }
            ratios.put(split, decimal(entry.getValue(), "split_ratio." + split));
        }
        BigDecimal sum = ratios.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (ratios.get("TRAIN").signum() <= 0
                || ratios.values().stream().anyMatch(ratio -> ratio.signum() < 0 || ratio.compareTo(BigDecimal.ONE) > 0)
                || sum.subtract(BigDecimal.ONE).abs().compareTo(new BigDecimal("0.000001")) > 0) {
            throw AppException.badRequest("Tỷ lệ TRAIN, VAL, TEST phải không âm, TRAIN > 0 và tổng bằng 1");
        }
        return ratios;
    }

    private String ratioJson(Map<String, BigDecimal> ratios) {
        return "{\"TRAIN\":" + ratios.get("TRAIN").stripTrailingZeros().toPlainString()
                + ",\"VAL\":" + ratios.get("VAL").stripTrailingZeros().toPlainString()
                + ",\"TEST\":" + ratios.get("TEST").stripTrailingZeros().toPlainString() + "}";
    }

    private OffsetDateTime parseDate(Object value, String field) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw AppException.badRequest(field + " là trường bắt buộc");
        }
        String text = String.valueOf(value);
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay().atOffset(ZoneOffset.UTC);
            }
            return OffsetDateTime.parse(text);
        } catch (RuntimeException exception) {
            throw AppException.badRequest(field + " phải là ngày ISO-8601 có múi giờ");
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

    private Boolean optionalBoolean(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        throw AppException.badRequest(field + " phải là true hoặc false");
    }

    private UUID optionalUuid(Object value, String field) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (IllegalArgumentException exception) {
            throw AppException.badRequest(field + " không hợp lệ");
        }
    }

    private UUID requiredUuid(Object value, String field) {
        UUID id = optionalUuid(value, field);
        if (id == null) {
            throw AppException.badRequest(field + " là trường bắt buộc");
        }
        return id;
    }

    private BigDecimal decimal(Object value, String field) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (RuntimeException exception) {
            throw AppException.badRequest(field + " phải là số hữu hạn");
        }
    }

    private int optionalInteger(Object value, int fallback, String field) {
        if (value == null || String.valueOf(value).isBlank()) {
            return fallback;
        }
        try {
            return new BigDecimal(String.valueOf(value)).intValueExact();
        } catch (RuntimeException exception) {
            throw AppException.badRequest(field + " phải là số nguyên");
        }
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

    private String requiredText(Object value, String field, int maxLength) {
        String text = optionalText(value, field, maxLength);
        if (text == null) {
            throw AppException.badRequest(field + " là trường bắt buộc");
        }
        return text;
    }

    private String optionalText(Object value, String field, int maxLength) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        text = text.trim();
        if (text.length() > maxLength) {
            throw AppException.badRequest(field + " vượt quá " + maxLength + " ký tự");
        }
        return text.isEmpty() ? null : text;
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return value == null ? 0 : Long.parseLong(String.valueOf(value));
    }

    private void appendCsvRow(StringBuilder csv, List<?> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(csvCell(values.get(i)));
        }
        csv.append("\r\n");
    }

    static String csvCell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (value instanceof String && text.stripLeading().matches("^[=+\\-@].*")) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private record Page(int page, int limit, long offset) {
    }
}
