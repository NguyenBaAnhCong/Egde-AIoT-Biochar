package vn.aiot.biochar.dao;

import static java.util.Map.entry;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dto.BulkActionResult;
import vn.aiot.biochar.dto.ImportResult;
import vn.aiot.biochar.dto.ImportRowError;
import vn.aiot.biochar.dto.PageResult;
import vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.modules.auth.AppUser;

@Repository
public class JdbcLaboratoryDao implements LaboratoryDao {

    private enum FieldType {
        TEXT, UUID, INSTANT, DECIMAL, INTEGER, BOOLEAN
    }

    private record Definition(
            String path,
            String name,
            String table,
            String primaryKey,
            String select,
            String orderBy,
            Map<String, FieldType> fields,
            Set<String> requiredFields,
            Set<String> nullableFields) {
    }

    private record FilterQuery(String where, List<Object> values) {
    }

    private record ImportRow(int line, Map<String, String> values) {
    }

    private record ParsedImport(int total, List<ImportRow> rows, List<ImportRowError> errors) {
    }

    private record PreparedImportRow(int line, Map<String, Object> values) {
    }

    private static final int MAX_IMPORT_BYTES = 1_400_000;
    private static final int MAX_IMPORT_ROWS = 2_000;
    private static final Set<String> SAMPLE_TYPES = Set.of("SOIL", "SOIL_SOLUTION", "PLANT", "BIOCHAR");
    private static final Set<String> SAMPLE_STATUSES =
            Set.of("COLLECTED", "RECEIVED", "ANALYZING", "COMPLETED", "REJECTED");
    private static final Set<String> RESULT_STATUSES = Set.of("DRAFT", "VERIFIED", "APPROVED", "REJECTED");
    private static final Set<String> BULK_ACTIONS = Set.of("verify", "approve", "reject");
    private static final List<String> IMPORT_COLUMNS = List.of(
            "sample_code", "parameter_code", "value", "unit", "method_code", "replicate_no", "analyzed_at");
    private static final List<Definition> DEFINITIONS = List.of(
            new Definition(
                    "methods", "Phương pháp xét nghiệm", "laboratory.lab_methods", "method_id",
                    """
                    SELECT m.method_id, m.method_code, m.parameter_code, p.name_vi AS parameter_name,
                           m.name, m.standard_ref, m.instrument, m.detection_limit,
                           m.quantification_limit, m.unit, p.unit AS parameter_unit
                      FROM laboratory.lab_methods m
                      JOIN ref.parameters p ON p.parameter_code = m.parameter_code
                    """,
                    "t.parameter_code, t.method_code",
                    Map.ofEntries(
                            entry("method_code", FieldType.TEXT),
                            entry("parameter_code", FieldType.TEXT),
                            entry("name", FieldType.TEXT),
                            entry("standard_ref", FieldType.TEXT),
                            entry("instrument", FieldType.TEXT),
                            entry("detection_limit", FieldType.DECIMAL),
                            entry("quantification_limit", FieldType.DECIMAL),
                            entry("unit", FieldType.TEXT)),
                    Set.of("method_code", "parameter_code", "name", "unit"),
                    Set.of("standard_ref", "instrument", "detection_limit", "quantification_limit")),
            new Definition(
                    "samples", "Mẫu phòng thí nghiệm", "laboratory.soil_samples", "sample_id",
                    """
                    SELECT s.sample_id, s.sample_code, s.plot_id, p.plot_code, p.site_id,
                           s.sample_type, s.sampled_at, s.depth_from_cm, s.depth_to_cm,
                           s.latitude, s.longitude, s.near_node_id, s.composite_of,
                           s.collected_by, s.received_at, s.status, s.notes,
                           (SELECT count(*) FROM laboratory.lab_results r
                             WHERE r.sample_id = s.sample_id AND r.result_status = 'DRAFT') AS draft_count,
                           (SELECT count(*) FROM laboratory.lab_results r
                             WHERE r.sample_id = s.sample_id AND r.result_status = 'VERIFIED') AS verified_count,
                           (SELECT count(*) FROM laboratory.lab_results r
                             WHERE r.sample_id = s.sample_id AND r.result_status = 'APPROVED') AS approved_count,
                           (SELECT count(*) FROM laboratory.lab_results r
                             WHERE r.sample_id = s.sample_id AND r.result_status = 'REJECTED') AS rejected_count
                      FROM laboratory.soil_samples s
                      JOIN farm.plots p ON p.plot_id = s.plot_id
                    """,
                    "t.sampled_at DESC, t.sample_code",
                    Map.ofEntries(
                            entry("sample_code", FieldType.TEXT),
                            entry("plot_id", FieldType.UUID),
                            entry("sample_type", FieldType.TEXT),
                            entry("sampled_at", FieldType.INSTANT),
                            entry("depth_from_cm", FieldType.DECIMAL),
                            entry("depth_to_cm", FieldType.DECIMAL),
                            entry("latitude", FieldType.DECIMAL),
                            entry("longitude", FieldType.DECIMAL),
                            entry("near_node_id", FieldType.UUID),
                            entry("composite_of", FieldType.INTEGER),
                            entry("collected_by", FieldType.UUID),
                            entry("received_at", FieldType.INSTANT),
                            entry("status", FieldType.TEXT),
                            entry("notes", FieldType.TEXT)),
                    Set.of("sample_code", "plot_id", "sampled_at"),
                    Set.of("depth_from_cm", "depth_to_cm", "latitude", "longitude", "near_node_id",
                            "composite_of", "collected_by", "received_at", "notes")),
            new Definition(
                    "results", "Kết quả phòng thí nghiệm", "laboratory.lab_results", "lab_result_id",
                    """
                    SELECT r.lab_result_id, r.sample_id, s.sample_code, s.plot_id, p.plot_code,
                           r.parameter_code, rp.name_vi AS parameter_name, r.value, r.unit,
                           r.method_id, m.method_code, r.replicate_no, r.below_lod,
                           r.analyzed_at, r.analyst_id, analyst.username AS analyst_username,
                           r.approved_by, approver.username AS approver_username,
                           r.result_status
                      FROM laboratory.lab_results r
                      JOIN laboratory.soil_samples s ON s.sample_id = r.sample_id
                      JOIN farm.plots p ON p.plot_id = s.plot_id
                      JOIN ref.parameters rp ON rp.parameter_code = r.parameter_code
                      LEFT JOIN laboratory.lab_methods m ON m.method_id = r.method_id
                      LEFT JOIN iam.users analyst ON analyst.user_id = r.analyst_id
                      LEFT JOIN iam.users approver ON approver.user_id = r.approved_by
                    """,
                    "t.analyzed_at DESC NULLS LAST, t.sample_code, t.parameter_code",
                    Map.ofEntries(
                            entry("sample_id", FieldType.UUID),
                            entry("parameter_code", FieldType.TEXT),
                            entry("value", FieldType.DECIMAL),
                            entry("unit", FieldType.TEXT),
                            entry("method_id", FieldType.UUID),
                            entry("replicate_no", FieldType.INTEGER),
                            entry("analyzed_at", FieldType.INSTANT)),
                    Set.of("sample_id", "parameter_code", "value", "replicate_no"),
                    Set.of("unit", "method_id", "analyzed_at")));

    private final JdbcTemplate jdbcTemplate;
    private final UserTransactionService transactions;

    public JdbcLaboratoryDao(
            JdbcTemplate jdbcTemplate,
            UserTransactionService transactions) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactions = transactions;
    }

    @Override
    public PageResult list(String resource, Map<String, String> query) {
        Definition definition = definition(resource);
        int page = parseInteger(query.get("page"), 1, "page");
        int limit = parseInteger(query.get("limit"), 20, "limit");
        if (page < 1 || limit < 1 || limit > 100) {
            throw invalid("limit", "Phân trang yêu cầu page >= 1 và limit trong khoảng 1 đến 100");
        }
        FilterQuery filters = filters(definition, query);
        String from = " FROM (" + definition.select() + ") t" + filters.where();
        Long total = jdbcTemplate.queryForObject(
                "SELECT count(*)" + from, Long.class, filters.values().toArray());
        List<Object> values = new ArrayList<>(filters.values());
        values.add(limit);
        values.add((long) (page - 1) * limit);
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT t.*" + from + " ORDER BY " + definition.orderBy() + " LIMIT ? OFFSET ?",
                this::mapRow,
                values.toArray());
        return new PageResult(rows, page, limit, total == null ? 0 : total);
    }

    @Override
    public Map<String, Object> get(String resource, String id) {
        return find(definition(resource), parseUuid(id, "id"));
    }

    @Override
    public Map<String, Object> create(String resource, AppUser actor, Map<String, Object> body) {
        Definition definition = definition(resource);
        Map<String, Object> data = normalize(definition, body);
        if ("samples".equals(resource)) {
            data.putIfAbsent("sample_type", "SOIL");
            data.putIfAbsent("status", "COLLECTED");
            data.putIfAbsent("collected_by", actor.id());
        } else if ("results".equals(resource)) {
            data.putIfAbsent("replicate_no", 1);
            data.put("analyst_id", actor.id());
            data.put("result_status", "DRAFT");
        }
        validate(definition, data);
        return transactions.execute(actor.id(), "Tạo " + definition.name(), () -> {
            checkRules(definition, data, null);
            UUID id = insert(definition, data);
            if ("results".equals(resource)) {
                refreshSampleStatus((UUID) data.get("sample_id"));
            }
            return find(definition, id);
        });
    }

    @Override
    public Map<String, Object> update(
            String resource, AppUser actor, String id, Map<String, Object> body) {
        Definition definition = definition(resource);
        UUID entityId = parseUuid(id, "id");
        Map<String, Object> data = normalize(definition, body);
        if (data.isEmpty()) {
            throw invalid("", "Không có trường nào để cập nhật");
        }
        return transactions.execute(actor.id(), "Cập nhật " + definition.name(), () -> {
            Map<String, Object> existing = find(definition, entityId);
            lockEntity(definition, entityId);
            if ("results".equals(resource) && !"DRAFT".equals(existing.get("result_status"))) {
                throw AppException.conflict("Chỉ được sửa kết quả khi còn ở trạng thái DRAFT");
            }
            UUID previousSampleId = "results".equals(resource) ? (UUID) existing.get("sample_id") : null;
            Map<String, Object> merged = new LinkedHashMap<>(existing);
            merged.putAll(data);
            if ("results".equals(resource)
                    && data.containsKey("method_id")
                    && !data.containsKey("unit")) {
                merged.put("unit", null);
            }
            validate(definition, merged);
            checkRules(definition, merged, existing);
            if ("results".equals(resource)) {
                data.put("unit", merged.get("unit"));
                data.put("below_lod", merged.get("below_lod"));
            }
            List<String> columns = new ArrayList<>(data.keySet());
            List<Object> values = new ArrayList<>(data.values());
            values.add(entityId);
            jdbcTemplate.update(
                    "UPDATE " + definition.table() + " SET " + assignments(columns)
                            + " WHERE " + definition.primaryKey() + " = ?",
                    values.toArray());
            if ("results".equals(resource)) {
                UUID currentSampleId = (UUID) merged.get("sample_id");
                refreshSampleStatus(previousSampleId);
                if (!currentSampleId.equals(previousSampleId)) {
                    refreshSampleStatus(currentSampleId);
                }
            }
            return find(definition, entityId);
        });
    }

    @Override
    public void delete(String resource, AppUser actor, String id) {
        Definition definition = definition(resource);
        UUID entityId = parseUuid(id, "id");
        transactions.execute(actor.id(), "Xóa " + definition.name(), () -> {
            Map<String, Object> existing = find(definition, entityId);
            lockEntity(definition, entityId);
            if ("samples".equals(resource)) {
                Integer count = jdbcTemplate.queryForObject(
                        "SELECT count(*)::int FROM laboratory.lab_results WHERE sample_id = ?",
                        Integer.class,
                        entityId);
                if (count != null && count > 0) {
                    throw AppException.conflict("Không thể xóa mẫu đã có kết quả phân tích");
                }
            }
            if ("results".equals(resource) && !"DRAFT".equals(existing.get("result_status"))) {
                throw AppException.conflict("Chỉ được xóa kết quả khi còn ở trạng thái DRAFT");
            }
            jdbcTemplate.update(
                    "DELETE FROM " + definition.table() + " WHERE " + definition.primaryKey() + " = ?",
                    entityId);
            if ("results".equals(resource)) {
                refreshSampleStatus((UUID) existing.get("sample_id"));
            }
            return null;
        });
    }

    @Override
    public Map<String, Object> applyResultAction(AppUser actor, String id, String action, String reason) {
        requireActionPermission(actor, action);
        validateAction(action, reason);
        UUID resultId = parseUuid(id, "id");
        String auditReason = auditReason(action, reason);
        return transactions.execute(actor.id(), auditReason, () ->
                applyResultActionInside(actor, resultId, action, reason));
    }

    @Override
    public BulkActionResult bulkAction(AppUser actor, String action, List<String> ids, String reason) {
        requireActionPermission(actor, action);
        validateAction(action, reason);
        if (ids == null || ids.isEmpty() || ids.size() > MAX_IMPORT_ROWS) {
            throw invalid("ids", "Chọn từ 1 đến 2000 kết quả");
        }
        List<UUID> resultIds = ids.stream().map(id -> parseUuid(id, "ids")).toList();
        if (new HashSet<>(resultIds).size() != resultIds.size()) {
            throw invalid("ids", "Danh sách không được chứa ID trùng lặp");
        }
        return transactions.execute(actor.id(), auditReason(action, reason), () -> {
            for (UUID resultId : resultIds) {
                applyResultActionInside(actor, resultId, action, reason);
            }
            return new BulkActionResult(action, resultIds.size());
        });
    }

    @Override
    public Map<String, Object> sensorVsLab(Map<String, String> query) {
        Set<String> allowed = Set.of("plot_id", "plot_code", "parameter_code", "from", "to");
        for (String key : query.keySet()) {
            if (!allowed.contains(key)) {
                throw invalid(key, "Bộ lọc không được hỗ trợ");
            }
        }
        StringBuilder where = new StringBuilder();
        List<Object> values = new ArrayList<>();
        addUuid(query, values, where, "plot_id", "v.plot_id");
        addExact(query, values, where, "plot_code", "p.plot_code");
        addExact(query, values, where, "parameter_code", "v.parameter_code");
        addTimestampFilter(query, values, where, "from", "v.sampled_at", true);
        addTimestampFilter(query, values, where, "to", "v.sampled_at", false);
        String from = " FROM laboratory.v_sensor_vs_lab v JOIN farm.plots p ON p.plot_id = v.plot_id" + where;
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT v.*, p.plot_code" + from + " ORDER BY v.sampled_at DESC, v.sample_code LIMIT 500",
                this::mapRow,
                values.toArray());
        List<Map<String, Object>> summary = jdbcTemplate.queryForList(
                """
                SELECT v.parameter_code, count(*) AS comparisons,
                       count(v.sensor_value) AS sensor_matches,
                       avg(v.diff_pct) AS average_diff_pct,
                       avg(abs(v.diff_pct)) AS average_absolute_diff_pct,
                       max(abs(v.diff_pct)) AS maximum_absolute_diff_pct
                """ + from + " GROUP BY v.parameter_code ORDER BY v.parameter_code",
                values.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", rows);
        result.put("summary", summary);
        result.put("limit", 500);
        return result;
    }

    @Override
    public byte[] createImportTemplate() {
        try (Workbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet input = workbook.createSheet("KetQua");
            Row header = input.createRow(0);
            String[] labels = {
                "Mã mẫu (sample_code)", "Mã chỉ tiêu (parameter_code)", "Giá trị (value)",
                "Đơn vị (unit)", "Mã phương pháp (method_code)", "Lần lặp (replicate_no)",
                "Thời điểm phân tích (analyzed_at)"
            };
            CellStyle headerStyle = workbook.createCellStyle();
            var bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);
            for (int i = 0; i < labels.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(labels[i]);
                cell.setCellStyle(headerStyle);
                input.setColumnWidth(i, 24 * 256);
            }
            input.createFreezePane(0, 1);

            Sheet catalog = workbook.createSheet("DanhMuc");
            Row catalogHeader = catalog.createRow(0);
            String[] catalogLabels = {"Mã chỉ tiêu", "Tên chỉ tiêu", "Đơn vị", "Mã phương pháp", "Tên phương pháp"};
            for (int i = 0; i < catalogLabels.length; i++) {
                catalogHeader.createCell(i).setCellValue(catalogLabels[i]);
                catalog.setColumnWidth(i, 26 * 256);
            }
            List<Map<String, Object>> methods = jdbcTemplate.queryForList(
                    """
                    SELECT p.parameter_code, p.name_vi, p.unit AS parameter_unit,
                           m.method_code, m.name AS method_name
                      FROM ref.parameters p
                      LEFT JOIN laboratory.lab_methods m ON m.parameter_code = p.parameter_code
                     ORDER BY p.parameter_code, m.method_code
                    """);
            for (int i = 0; i < methods.size(); i++) {
                Map<String, Object> method = methods.get(i);
                Row row = catalog.createRow(i + 1);
                row.createCell(0).setCellValue(String.valueOf(method.get("parameter_code")));
                row.createCell(1).setCellValue(String.valueOf(method.get("name_vi")));
                row.createCell(2).setCellValue(String.valueOf(method.get("parameter_unit")));
                row.createCell(3).setCellValue(method.get("method_code") == null
                        ? ""
                        : String.valueOf(method.get("method_code")));
                row.createCell(4).setCellValue(method.get("method_name") == null
                        ? ""
                        : String.valueOf(method.get("method_name")));
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Không thể tạo file mẫu kết quả phòng thí nghiệm", exception);
        }
    }

    @Override
    public ImportResult importResults(AppUser actor, String fileBase64, Boolean dryRun) {
        ParsedImport parsed = parseImport(fileBase64);
        boolean previewOnly = dryRun == null || dryRun;
        if (previewOnly) {
            return processImport(actor, parsed, true);
        }
        return transactions.execute(actor.id(), "Nhập kết quả phòng thí nghiệm từ Excel", () ->
                processImport(actor, parsed, false));
    }

    private ImportResult processImport(AppUser actor, ParsedImport parsed, boolean dryRun) {
        List<ImportRowError> errors = new ArrayList<>(parsed.errors());
        List<PreparedImportRow> preparedRows = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (ImportRow row : parsed.rows()) {
            try {
                Map<String, Object> values = prepareImportRow(actor, row);
                String key = values.get("sample_id") + "|" + values.get("parameter_code") + "|"
                        + values.get("replicate_no");
                if (!seenKeys.add(key)) {
                    errors.add(new ImportRowError(row.line(), "replicate_no",
                            "Dòng bị trùng sample_code, parameter_code và replicate_no trong file"));
                    continue;
                }
                preparedRows.add(new PreparedImportRow(row.line(), values));
            } catch (AppException exception) {
                if (exception.details().isEmpty()) {
                    errors.add(new ImportRowError(row.line(), "row", exception.getMessage()));
                } else {
                    ErrorDetail detail = exception.details().getFirst();
                    String field = "method_id".equals(detail.field()) ? "method_code" : detail.field();
                    errors.add(new ImportRowError(row.line(), field, detail.message()));
                }
            }
        }
        boolean validFile = errors.isEmpty() && preparedRows.size() == parsed.total();
        int inserted = 0;
        if (!dryRun && validFile) {
            for (PreparedImportRow row : preparedRows) {
                insertResult(row.values());
                refreshSampleStatus((UUID) row.values().get("sample_id"));
                inserted++;
            }
        }
        List<Map<String, Object>> preview = preparedRows.stream()
                .limit(100)
                .map(row -> Map.<String, Object>of(
                        "line", row.line(),
                        "sample_id", row.values().get("sample_id"),
                        "parameter_code", row.values().get("parameter_code"),
                        "value", row.values().get("value"),
                        "unit", row.values().get("unit"),
                        "replicate_no", row.values().get("replicate_no")))
                .toList();
        return new ImportResult(parsed.total(), preparedRows.size(), errors, inserted, preview);
    }

    private Map<String, Object> prepareImportRow(AppUser actor, ImportRow row) {
        Map<String, String> cells = row.values();
        List<ImportRowError> rowErrors = new ArrayList<>();
        for (String required : List.of("sample_code", "parameter_code", "value")) {
            if (isBlank(cells.get(required))) {
                rowErrors.add(new ImportRowError(row.line(), required, "Trường bắt buộc"));
            }
        }
        if (!rowErrors.isEmpty()) {
            throw rowValidationException(rowErrors);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sample_id", lookupSampleId(cells.get("sample_code")));
        data.put("parameter_code", cells.get("parameter_code").trim());
        data.put("value", parseDecimal(cells.get("value"), "value"));
        String replicate = cells.get("replicate_no");
        data.put("replicate_no", isBlank(replicate) ? 1 : parseInteger(replicate, "replicate_no"));
        String methodCode = cells.get("method_code");
        if (!isBlank(methodCode)) {
            Map<String, Object> method = lookupMethodByCode(methodCode.trim());
            data.put("method_id", method.get("method_id"));
        } else {
            data.put("method_id", null);
        }
        data.put("unit", isBlank(cells.get("unit")) ? null : cells.get("unit").trim());
        data.put("analyzed_at", isBlank(cells.get("analyzed_at"))
                ? null
                : parseTimestamp(cells.get("analyzed_at"), "analyzed_at"));
        data.put("analyst_id", actor.id());
        data.put("result_status", "DRAFT");
        validate(definition("results"), data);
        checkResultRules(data, null);
        return data;
    }

    private ParsedImport parseImport(String fileBase64) {
        if (isBlank(fileBase64)) {
            return new ParsedImport(0, List.of(),
                    List.of(new ImportRowError(1, "file_base64", "Cần gửi file Excel mã hóa Base64")));
        }
        if (fileBase64.length() > (MAX_IMPORT_BYTES * 4L / 3L) + 8) {
            return new ParsedImport(0, List.of(),
                    List.of(new ImportRowError(1, "file_base64", "File vượt quá giới hạn 1,4 MB")));
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(fileBase64);
        } catch (IllegalArgumentException exception) {
            return new ParsedImport(0, List.of(),
                    List.of(new ImportRowError(1, "file_base64", "Dữ liệu Base64 không hợp lệ")));
        }
        if (bytes.length > MAX_IMPORT_BYTES) {
            return new ParsedImport(0, List.of(),
                    List.of(new ImportRowError(1, "file_base64", "File vượt quá giới hạn 1,4 MB")));
        }
        try (Workbook workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(
                new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("KetQua");
            if (sheet == null || sheet.getPhysicalNumberOfRows() == 0) {
                return new ParsedImport(0, List.of(),
                        List.of(new ImportRowError(1, "KetQua", "File thiếu sheet KetQua hoặc hàng tiêu đề")));
            }
            DataFormatter formatter = new DataFormatter(java.util.Locale.ROOT);
            Row header = sheet.getRow(0);
            if (header == null) {
                return new ParsedImport(0, List.of(),
                        List.of(new ImportRowError(1, "header", "Không tìm thấy hàng tiêu đề")));
            }
            Map<String, Integer> columns = new HashMap<>();
            List<ImportRowError> errors = new ArrayList<>();
            for (Cell cell : header) {
                String key = headerKey(formatter.formatCellValue(cell));
                if (IMPORT_COLUMNS.contains(key)) {
                    if (columns.putIfAbsent(key, cell.getColumnIndex()) != null) {
                        errors.add(new ImportRowError(1, key, "Cột bị lặp trong tiêu đề"));
                    }
                }
            }
            for (String required : List.of("sample_code", "parameter_code", "value")) {
                if (!columns.containsKey(required)) {
                    errors.add(new ImportRowError(1, required, "Thiếu cột bắt buộc trong tiêu đề"));
                }
            }
            List<ImportRow> rows = new ArrayList<>();
            int total = 0;
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row excelRow = sheet.getRow(rowIndex);
                if (excelRow == null || rowIsBlank(excelRow, columns, formatter)) {
                    continue;
                }
                total++;
                if (total > MAX_IMPORT_ROWS) {
                    errors.add(new ImportRowError(rowIndex + 1, "file", "File vượt quá 2000 dòng dữ liệu"));
                    break;
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (Map.Entry<String, Integer> column : columns.entrySet()) {
                    Cell cell = excelRow.getCell(column.getValue(), Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    if (cell != null && cell.getCellType() == CellType.FORMULA) {
                        errors.add(new ImportRowError(rowIndex + 1, column.getKey(),
                                "Không chấp nhận công thức Excel; hãy dán giá trị tĩnh"));
                    } else {
                        values.put(column.getKey(), cellText(cell, column.getKey(), formatter));
                    }
                }
                rows.add(new ImportRow(rowIndex + 1, values));
            }
            return new ParsedImport(total, rows, errors);
        } catch (IOException | EncryptedDocumentException exception) {
            return new ParsedImport(0, List.of(),
                    List.of(new ImportRowError(1, "file_base64", "File Excel không đọc được hoặc bị mã hóa")));
        }
    }

    private String cellText(Cell cell, String column, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        if ("value".equals(column) && cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        if ("analyzed_at".equals(column) && cell.getCellType() == CellType.NUMERIC
                && DateUtil.isCellDateFormatted(cell)) {
            LocalDateTime dateTime = DateUtil.getLocalDateTime(cell.getNumericCellValue());
            return dateTime.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toOffsetDateTime().toString();
        }
        return formatter.formatCellValue(cell).trim();
    }

    private boolean rowIsBlank(Row row, Map<String, Integer> columns, DataFormatter formatter) {
        return columns.values().stream()
                .map(index -> row.getCell(index, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL))
                .allMatch(cell -> cell == null || formatter.formatCellValue(cell).isBlank());
    }

    private String headerKey(String header) {
        int open = header.lastIndexOf('(');
        int close = header.lastIndexOf(')');
        return open >= 0 && close > open
                ? header.substring(open + 1, close).trim().toLowerCase(java.util.Locale.ROOT)
                : "";
    }

    private Map<String, Object> lookupMethodByCode(String methodCode) {
        List<Map<String, Object>> methods = jdbcTemplate.queryForList(
                "SELECT method_id, parameter_code, unit, detection_limit FROM laboratory.lab_methods WHERE method_code = ?",
                methodCode);
        if (methods.isEmpty()) {
            throw invalid("method_code", "Mã phương pháp không tồn tại");
        }
        return methods.getFirst();
    }

    private UUID lookupSampleId(String sampleCode) {
        List<UUID> samples = jdbcTemplate.query(
                "SELECT sample_id FROM laboratory.soil_samples WHERE sample_code = ?",
                (rs, rowNumber) -> rs.getObject("sample_id", UUID.class),
                sampleCode.trim());
        if (samples.isEmpty()) {
            throw invalid("sample_code", "Mã mẫu không tồn tại");
        }
        return samples.getFirst();
    }

    private AppException rowValidationException(List<ImportRowError> errors) {
        ImportRowError first = errors.getFirst();
        return invalid(first.field(), first.message());
    }

    private Map<String, Object> applyResultActionInside(
            AppUser actor, UUID resultId, String action, String reason) {
        Map<String, Object> result = find(definition("results"), resultId);
        jdbcTemplate.queryForList(
                "SELECT 1 FROM laboratory.lab_results WHERE lab_result_id = ? FOR UPDATE", resultId);
        String status = String.valueOf(result.get("result_status"));
        if (!"REJECTED".equals(result.get("result_status"))) {
            assertSampleNotRejected((UUID) result.get("sample_id"));
        }
        String targetStatus;
        UUID approvedBy = (UUID) result.get("approved_by");
        switch (action) {
            case "verify" -> {
                if (!"DRAFT".equals(status)) {
                    throw AppException.conflict("Chỉ có thể xác minh kết quả đang ở trạng thái DRAFT");
                }
                targetStatus = "VERIFIED";
            }
            case "approve" -> {
                if (!"VERIFIED".equals(status)) {
                    throw AppException.conflict("Chỉ có thể duyệt kết quả đang ở trạng thái VERIFIED");
                }
                UUID analystId = (UUID) result.get("analyst_id");
                if (!actor.roles().contains("ADMIN") && actor.id().equals(analystId)) {
                    throw AppException.forbidden("Người phân tích không được tự duyệt kết quả của mình");
                }
                targetStatus = "APPROVED";
                approvedBy = actor.id();
            }
            case "reject" -> {
                if (!Set.of("DRAFT", "VERIFIED").contains(status)) {
                    throw AppException.conflict("Chỉ có thể loại kết quả đang ở trạng thái DRAFT hoặc VERIFIED");
                }
                targetStatus = "REJECTED";
            }
            default -> throw invalid("action", "Thao tác không hợp lệ");
        }
        jdbcTemplate.update(
                "UPDATE laboratory.lab_results SET result_status = ?, approved_by = ? WHERE lab_result_id = ?",
                targetStatus,
                approvedBy,
                resultId);
        refreshSampleStatus((UUID) result.get("sample_id"));
        return find(definition("results"), resultId);
    }

    private void checkRules(Definition definition, Map<String, Object> row, Map<String, Object> existing) {
        switch (definition.path()) {
            case "methods" -> requireExists(
                    "SELECT 1 FROM ref.parameters WHERE parameter_code = ?",
                    String.valueOf(row.get("parameter_code")),
                    "Chỉ tiêu không tồn tại");
            case "samples" -> {
                requireExists(
                        "SELECT 1 FROM farm.plots WHERE plot_id = ?",
                        (UUID) row.get("plot_id"),
                        "Ô thí nghiệm không tồn tại");
                validateSampleDepth(row);
            }
            case "results" -> checkResultRules(row, existing);
            default -> throw AppException.notFound("Không tìm thấy tài nguyên laboratory: " + definition.path());
        }
    }

    private void checkResultRules(Map<String, Object> row, Map<String, Object> existing) {
        UUID sampleId = (UUID) row.get("sample_id");
        List<String> sampleStatuses = jdbcTemplate.query(
                "SELECT status FROM laboratory.soil_samples WHERE sample_id = ? FOR UPDATE",
                (rs, rowNumber) -> rs.getString("status"),
                sampleId);
        if (sampleStatuses.isEmpty()) {
            throw AppException.notFound("Mẫu phòng thí nghiệm không tồn tại");
        }
        if ("REJECTED".equals(sampleStatuses.getFirst())) {
            throw AppException.conflict("Không thể nhập kết quả cho mẫu đã bị loại");
        }
        String parameterCode = String.valueOf(row.get("parameter_code"));
        List<Map<String, Object>> parameters = jdbcTemplate.queryForList(
                "SELECT unit, physical_min, physical_max FROM ref.parameters WHERE parameter_code = ?",
                parameterCode);
        if (parameters.isEmpty()) {
            throw AppException.notFound("Chỉ tiêu không tồn tại");
        }
        Map<String, Object> parameter = parameters.getFirst();
        BigDecimal value = (BigDecimal) row.get("value");
        BigDecimal physicalMin = (BigDecimal) parameter.get("physical_min");
        BigDecimal physicalMax = (BigDecimal) parameter.get("physical_max");
        if ((physicalMin != null && value.compareTo(physicalMin) < 0)
                || (physicalMax != null && value.compareTo(physicalMax) > 0)) {
            throw invalid("value", "Giá trị nằm ngoài khoảng vật lý cho phép của chỉ tiêu "
                    + parameterCode + " (" + physicalMin + " đến " + physicalMax + ")");
        }
        BigDecimal detectionLimit = null;
        UUID methodId = (UUID) row.get("method_id");
        if (methodId != null) {
            List<Map<String, Object>> methods = jdbcTemplate.queryForList(
                    "SELECT parameter_code, unit, detection_limit FROM laboratory.lab_methods WHERE method_id = ?",
                    methodId);
            if (methods.isEmpty()) {
                throw AppException.notFound("Phương pháp xét nghiệm không tồn tại");
            }
            Map<String, Object> method = methods.getFirst();
            if (!parameterCode.equals(method.get("parameter_code"))) {
                throw invalid("method_id", "Phương pháp không thuộc chỉ tiêu đã chọn");
            }
            if (row.get("unit") == null || String.valueOf(row.get("unit")).isBlank()) {
                row.put("unit", method.get("unit"));
            }
            detectionLimit = (BigDecimal) method.get("detection_limit");
        }
        if (row.get("unit") == null || String.valueOf(row.get("unit")).isBlank()) {
            throw invalid("unit", "Đơn vị bắt buộc nếu không chọn phương pháp");
        }
        String referenceUnit = String.valueOf(parameter.get("unit"));
        if (!referenceUnit.equals(String.valueOf(row.get("unit")).trim())) {
            throw invalid("unit", "Đơn vị phải là " + referenceUnit + " theo chỉ tiêu " + parameterCode);
        }
        int replicateNo = integerValue(row.get("replicate_no"), "replicate_no");
        if (replicateNo < 1 || replicateNo > Short.MAX_VALUE) {
            throw invalid("replicate_no", "Lần lặp phải từ 1 đến 32767");
        }
        row.put("below_lod", detectionLimit != null && value.compareTo(detectionLimit) < 0);
        UUID currentResultId = existing == null ? null : (UUID) existing.get("lab_result_id");
        Integer duplicateCount = jdbcTemplate.queryForObject(
                """
                SELECT count(*)::int
                  FROM laboratory.lab_results
                 WHERE sample_id = ? AND parameter_code = ? AND replicate_no = ?
                   AND lab_result_id IS DISTINCT FROM ?
                """,
                Integer.class,
                sampleId,
                parameterCode,
                replicateNo,
                currentResultId);
        if (duplicateCount != null && duplicateCount > 0) {
            throw conflict("replicate_no", "Kết quả cho mẫu, chỉ tiêu và lần lặp này đã tồn tại");
        }
    }

    private void validateSampleDepth(Map<String, Object> row) {
        BigDecimal from = (BigDecimal) row.get("depth_from_cm");
        BigDecimal to = (BigDecimal) row.get("depth_to_cm");
        if (from != null && from.signum() < 0) {
            throw invalid("depth_from_cm", "Độ sâu không được âm");
        }
        if (to != null && to.signum() < 0) {
            throw invalid("depth_to_cm", "Độ sâu không được âm");
        }
        if (from != null && to != null && to.compareTo(from) <= 0) {
            throw invalid("depth_to_cm", "Độ sâu kết thúc phải lớn hơn độ sâu bắt đầu");
        }
        validateCoordinate("latitude", (BigDecimal) row.get("latitude"), -90, 90);
        validateCoordinate("longitude", (BigDecimal) row.get("longitude"), -180, 180);
        Object compositeValue = row.get("composite_of");
        Integer compositeOf = isBlank(compositeValue) ? null : integerValue(compositeValue, "composite_of");
        if (compositeOf != null && (compositeOf < 1 || compositeOf > Short.MAX_VALUE)) {
            throw invalid("composite_of", "Số mẫu gộp phải từ 1 đến 32767");
        }
    }

    private void validateCoordinate(String field, BigDecimal value, int min, int max) {
        if (value != null && (value.compareTo(BigDecimal.valueOf(min)) < 0
                || value.compareTo(BigDecimal.valueOf(max)) > 0)) {
            throw invalid(field, "Tọa độ nằm ngoài giới hạn cho phép");
        }
    }

    private void refreshSampleStatus(UUID sampleId) {
        jdbcTemplate.update(
                """
                UPDATE laboratory.soil_samples s
                   SET status = CASE
                       WHEN s.status = 'REJECTED' THEN 'REJECTED'
                       WHEN NOT EXISTS (
                           SELECT 1 FROM laboratory.lab_results r WHERE r.sample_id = s.sample_id
                       ) THEN CASE WHEN s.received_at IS NULL THEN 'COLLECTED' ELSE 'RECEIVED' END
                       WHEN EXISTS (
                           SELECT 1 FROM laboratory.lab_results r
                            WHERE r.sample_id = s.sample_id
                              AND r.result_status NOT IN ('APPROVED','REJECTED')
                       ) THEN 'ANALYZING'
                       ELSE 'COMPLETED'
                   END
                 WHERE s.sample_id = ?
                """,
                sampleId);
    }

    private void assertSampleNotRejected(UUID sampleId) {
        List<String> statuses = jdbcTemplate.query(
                "SELECT status FROM laboratory.soil_samples WHERE sample_id = ?",
                (rs, rowNumber) -> rs.getString("status"),
                sampleId);
        if (statuses.isEmpty()) {
            throw AppException.notFound("Mẫu phòng thí nghiệm không tồn tại");
        }
        if ("REJECTED".equals(statuses.getFirst())) {
            throw AppException.conflict("Mẫu đã bị loại và không thể thay đổi kết quả");
        }
    }

    private void validateAction(String action, String reason) {
        if (!BULK_ACTIONS.contains(action)) {
            throw invalid("action", "Thao tác phải là verify, approve hoặc reject");
        }
        if ("reject".equals(action) && isBlank(reason)) {
            throw invalid("reason", "Cần nêu lý do loại kết quả");
        }
    }

    private void requireActionPermission(AppUser actor, String action) {
        if (!BULK_ACTIONS.contains(action)) {
            throw invalid("action", "Thao tác phải là verify, approve hoặc reject");
        }
        String permission = "verify".equals(action) ? "laboratory.write" : "laboratory.approve";
        if (!actor.permissions().contains(permission)) {
            throw AppException.forbidden("Không có quyền " + permission);
        }
    }

    private String auditReason(String action, String reason) {
        return "reject".equals(action) ? "Loại kết quả: " + reason : "Thao tác lab: " + action;
    }

    private UUID insert(Definition definition, Map<String, Object> data) {
        List<String> columns = new ArrayList<>(data.keySet());
        String sql = "INSERT INTO " + definition.table() + " (" + String.join(", ", columns)
                + ") VALUES (" + placeholders(columns.size()) + ") RETURNING " + definition.primaryKey();
        return jdbcTemplate.queryForObject(sql, UUID.class, data.values().toArray());
    }

    private void insertResult(Map<String, Object> data) {
        insert(definition("results"), data);
    }

    private void lockEntity(Definition definition, UUID id) {
        jdbcTemplate.queryForList(
                "SELECT 1 FROM " + definition.table() + " WHERE " + definition.primaryKey() + " = ? FOR UPDATE",
                id);
    }

    private Definition definition(String resource) {
        return DEFINITIONS.stream()
                .filter(item -> item.path().equals(resource))
                .findFirst()
                .orElseThrow(() -> AppException.notFound("Không tìm thấy tài nguyên laboratory: " + resource));
    }

    private Map<String, Object> find(Definition definition, UUID id) {
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT t.* FROM (" + definition.select() + ") t WHERE t."
                        + definition.primaryKey() + " = ?",
                this::mapRow,
                id);
        if (rows.isEmpty()) {
            throw AppException.notFound(definition.name() + " không tồn tại");
        }
        return rows.getFirst();
    }

    private FilterQuery filters(Definition definition, Map<String, String> query) {
        Set<String> allowed = switch (definition.path()) {
            case "methods" -> Set.of("page", "limit", "parameter_code");
            case "samples" -> Set.of(
                    "page", "limit", "plot_id", "plot_code", "status", "sample_type", "from", "to", "q");
            case "results" -> Set.of(
                    "page", "limit", "sample_id", "plot_id", "plot_code", "parameter_code", "method_id", "status");
            default -> Set.of("page", "limit");
        };
        for (String key : query.keySet()) {
            if (!allowed.contains(key)) {
                throw invalid(key, "Bộ lọc không được hỗ trợ");
            }
        }
        StringBuilder where = new StringBuilder();
        List<Object> values = new ArrayList<>();
        switch (definition.path()) {
            case "methods" -> addExact(query, values, where, "parameter_code", "t.parameter_code");
            case "samples" -> {
                addUuid(query, values, where, "plot_id", "t.plot_id");
                addExact(query, values, where, "plot_code", "t.plot_code");
                addEnum(query, values, where, "status", "t.status", SAMPLE_STATUSES);
                addEnum(query, values, where, "sample_type", "t.sample_type", SAMPLE_TYPES);
                addTimestampFilter(query, values, where, "from", "t.sampled_at", true);
                addTimestampFilter(query, values, where, "to", "t.sampled_at", false);
                addSearch(query, values, where, "q", "t.sample_code", "t.plot_code");
            }
            case "results" -> {
                addUuid(query, values, where, "sample_id", "t.sample_id");
                addUuid(query, values, where, "plot_id", "t.plot_id");
                addExact(query, values, where, "plot_code", "t.plot_code");
                addExact(query, values, where, "parameter_code", "t.parameter_code");
                addUuid(query, values, where, "method_id", "t.method_id");
                addEnum(query, values, where, "status", "t.result_status", RESULT_STATUSES);
            }
            default -> throw AppException.notFound("Không tìm thấy tài nguyên laboratory: " + definition.path());
        }
        return new FilterQuery(where.toString(), values);
    }

    private void validate(Definition definition, Map<String, Object> row) {
        for (String field : definition.requiredFields()) {
            if (row.get(field) == null) {
                throw invalid(field, "Trường bắt buộc");
            }
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (!(entry.getValue() instanceof String text)) {
                continue;
            }
            String field = entry.getKey();
            if (text.isBlank() && definition.requiredFields().contains(field)) {
                throw invalid(field, "Không được để trống");
            }
            int maxLength = field.endsWith("_code") ? 32
                    : "name".equals(field) ? 255
                    : "standard_ref".equals(field) || "instrument".equals(field) ? 128
                    : "unit".equals(field) ? 32
                    : Integer.MAX_VALUE;
            if (text.length() > maxLength) {
                throw invalid(field, "Tối đa " + maxLength + " ký tự");
            }
        }
        switch (definition.path()) {
            case "methods" -> {
                validateNonNegative("detection_limit", (BigDecimal) row.get("detection_limit"));
                validateNonNegative("quantification_limit", (BigDecimal) row.get("quantification_limit"));
            }
            case "samples" -> {
                String sampleType = String.valueOf(row.get("sample_type"));
                String status = String.valueOf(row.get("status"));
                if (!SAMPLE_TYPES.contains(sampleType)) {
                    throw invalid("sample_type", "Loại mẫu không hợp lệ");
                }
                if (!SAMPLE_STATUSES.contains(status)) {
                    throw invalid("status", "Trạng thái mẫu không hợp lệ");
                }
                validateSampleDepth(row);
            }
            case "results" -> {
                int replicateNo = integerValue(row.get("replicate_no"), "replicate_no");
                if (replicateNo < 1 || replicateNo > Short.MAX_VALUE) {
                    throw invalid("replicate_no", "Lần lặp phải từ 1 đến 32767");
                }
            }
            default -> throw AppException.notFound("Không tìm thấy tài nguyên laboratory: " + definition.path());
        }
    }

    private void validateNonNegative(String field, BigDecimal value) {
        if (value != null && value.signum() < 0) {
            throw invalid(field, "Giá trị không được âm");
        }
    }

    private Object normalizeValue(String field, FieldType type, Object value) {
        try {
            return switch (type) {
                case TEXT -> {
                    if (!(value instanceof String text)) {
                        throw invalid(field, "Phải là văn bản");
                    }
                    yield text.trim();
                }
                case UUID -> value instanceof UUID uuid ? uuid : UUID.fromString(String.valueOf(value));
                case INSTANT -> parseTimestamp(value, field);
                case DECIMAL -> value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
                case INTEGER -> value instanceof Integer integer ? integer
                        : new BigDecimal(String.valueOf(value)).intValueExact();
                case BOOLEAN -> {
                    if (!(value instanceof Boolean bool)) {
                        throw invalid(field, "Phải là true hoặc false");
                    }
                    yield bool;
                }
            };
        } catch (IllegalArgumentException | ArithmeticException | DateTimeParseException exception) {
            throw invalid(field, "Giá trị trường không hợp lệ");
        }
    }

    private Map<String, Object> normalize(Definition definition, Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw invalid("", "Dữ liệu gửi lên không được để trống");
        }
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : body.entrySet()) {
            String field = entry.getKey();
            FieldType type = definition.fields().get(field);
            if (type == null) {
                throw invalid(field, "Trường không được hỗ trợ");
            }
            Object value = entry.getValue();
            if (value == null) {
                if (!definition.nullableFields().contains(field)) {
                    throw invalid(field, "Trường này không được để trống");
                }
                normalized.put(field, null);
                continue;
            }
            normalized.put(field, normalizeValue(field, type, value));
        }
        return normalized;
    }

    private Map<String, Object> mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= resultSet.getMetaData().getColumnCount(); i++) {
            row.put(resultSet.getMetaData().getColumnLabel(i), resultSet.getObject(i));
        }
        return row;
    }

    private void addExact(
            Map<String, String> query, List<Object> values, StringBuilder where, String key, String column) {
        String value = query.get(key);
        if (value != null && !value.isBlank()) {
            addClause(values, where, column + " = ?", value.trim());
        }
    }

    private void addEnum(
            Map<String, String> query,
            List<Object> values,
            StringBuilder where,
            String key,
            String column,
            Set<String> allowed) {
        String value = query.get(key);
        if (value != null && !value.isBlank()) {
            if (!allowed.contains(value)) {
                throw invalid(key, "Giá trị bộ lọc không hợp lệ");
            }
            addClause(values, where, column + " = ?", value);
        }
    }

    private void addUuid(
            Map<String, String> query, List<Object> values, StringBuilder where, String key, String column) {
        String value = query.get(key);
        if (value != null && !value.isBlank()) {
            addClause(values, where, column + " = ?", parseUuid(value, key));
        }
    }

    private void addTimestampFilter(
            Map<String, String> query,
            List<Object> values,
            StringBuilder where,
            String key,
            String column,
            boolean lowerBound) {
        String value = query.get(key);
        if (value == null || value.isBlank()) {
            return;
        }
        Timestamp timestamp = parseFilterTimestamp(value, key);
        if (lowerBound) {
            addClause(values, where, column + " >= ?", timestamp);
        } else {
            if (isDateOnly(value)) {
                timestamp = Timestamp.from(timestamp.toInstant().plus(java.time.Duration.ofDays(1)));
                addClause(values, where, column + " < ?", timestamp);
            } else {
                addClause(values, where, column + " <= ?", timestamp);
            }
        }
    }

    private Timestamp parseFilterTimestamp(String value, String field) {
        if (isDateOnly(value)) {
            try {
                return Timestamp.from(LocalDate.parse(value).atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh"))
                        .toInstant());
            } catch (DateTimeParseException exception) {
                throw invalid(field, "Ngày phải có định dạng YYYY-MM-DD hợp lệ");
            }
        }
        return parseTimestamp(value, field);
    }

    private boolean isDateOnly(String value) {
        return value.length() == 10 && value.charAt(4) == '-' && value.charAt(7) == '-';
    }

    private void addSearch(
            Map<String, String> query, List<Object> values, StringBuilder where, String key, String... columns) {
        String value = query.get(key);
        if (value == null || value.isBlank()) {
            return;
        }
        String expression = String.join(" OR ", java.util.Arrays.stream(columns)
                .map(column -> column + " ILIKE '%' || ? || '%'")
                .toList());
        addClause(values, where, "(" + expression + ")",
                java.util.Collections.nCopies(columns.length, value.trim()).toArray());
    }

    private void addClause(List<Object> values, StringBuilder where, String expression, Object... parameters) {
        where.append(where.isEmpty() ? " WHERE " : " AND ").append(expression);
        values.addAll(List.of(parameters));
    }

    private int parseInteger(String value, int defaultValue, String field) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw invalid(field, "Phải là số nguyên");
        }
    }

    private int parseInteger(String value, String field) {
        try {
            return new BigDecimal(value).intValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw invalid(field, "Phải là số nguyên");
        }
    }

    private int integerValue(Object value, String field) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return new BigDecimal(String.valueOf(value)).intValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw invalid(field, "Phải là số nguyên");
        }
    }

    private BigDecimal parseDecimal(String value, String field) {
        try {
            String normalized = value.trim();
            if (normalized.contains(",") && !normalized.contains(".")) {
                normalized = normalized.replace(',', '.');
            }
            return new BigDecimal(normalized);
        } catch (NumberFormatException exception) {
            throw invalid(field, "Giá trị phải là số hợp lệ");
        }
    }

    private Timestamp parseTimestamp(Object value, String field) {
        if (value instanceof Timestamp timestamp) {
            return timestamp;
        }
        if (value instanceof Instant instant) {
            return Timestamp.from(instant);
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return Timestamp.from(offsetDateTime.toInstant());
        }
        String text = String.valueOf(value);
        try {
            return Timestamp.from(OffsetDateTime.parse(text).toInstant());
        } catch (DateTimeParseException exception) {
            try {
                return Timestamp.from(Instant.parse(text));
            } catch (DateTimeParseException secondException) {
                throw invalid(field, "Thời điểm phải có định dạng ISO-8601 kèm múi giờ");
            }
        }
    }

    private String placeholders(int size) {
        return String.join(", ", java.util.Collections.nCopies(size, "?"));
    }

    private String assignments(List<String> columns) {
        return String.join(", ", columns.stream().map(column -> column + " = ?").toList());
    }

    private boolean isBlank(Object value) {
        return value == null || String.valueOf(value).isBlank();
    }

    private void requireExists(String sql, Object value, String message) {
        List<Integer> rows = jdbcTemplate.query(sql, (rs, rowNumber) -> 1, value);
        if (rows.isEmpty()) {
            throw AppException.notFound(message);
        }
    }

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw invalid(field, "Phải là UUID hợp lệ");
        }
    }

    private AppException invalid(String field, String message) {
        return new AppException(400, "VALIDATION_ERROR", message, List.of(new ErrorDetail(field, message)));
    }

    private AppException conflict(String field, String message) {
        return new AppException(409, "CONFLICT", message, List.of(new ErrorDetail(field, message)));
    }
}
