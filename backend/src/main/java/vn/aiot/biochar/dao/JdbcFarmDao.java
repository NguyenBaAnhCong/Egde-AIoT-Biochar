package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dto.PageResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;

@Repository
public class JdbcFarmDao implements FarmDao {

    private enum FieldType {
        TEXT, UUID, DATE, DECIMAL, INTEGER, JSON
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

    private static final Set<String> PLOT_STATUSES = Set.of("ACTIVE", "FALLOW", "INACTIVE", "RETIRED");
    private static final List<Definition> DEFINITIONS = List.of(
            new Definition(
                    "sites", "Khu thí nghiệm", "farm.sites", "site_id",
                    """
                    SELECT s.site_id, s.organization_id, s.site_code, s.name, s.province, s.district,
                           s.latitude, s.longitude, s.elevation_m, s.climate_zone, s.created_at, s.updated_at,
                           (SELECT count(*) FROM farm.plots p WHERE p.site_id = s.site_id) AS plot_count
                      FROM farm.sites s
                    """,
                    "t.site_code",
                    Map.ofEntries(
                            Map.entry("site_code", FieldType.TEXT),
                            Map.entry("name", FieldType.TEXT),
                            Map.entry("organization_id", FieldType.UUID),
                            Map.entry("province", FieldType.TEXT),
                            Map.entry("district", FieldType.TEXT),
                            Map.entry("latitude", FieldType.DECIMAL),
                            Map.entry("longitude", FieldType.DECIMAL),
                            Map.entry("elevation_m", FieldType.DECIMAL),
                            Map.entry("climate_zone", FieldType.TEXT)),
                    Set.of("site_code", "name"),
                    Set.of("organization_id", "province", "district", "latitude", "longitude",
                            "elevation_m", "climate_zone")),
            new Definition(
                    "plots", "Ô thí nghiệm", "farm.plots", "plot_id",
                    """
                    SELECT p.plot_id, p.site_id, s.site_code, p.plot_code, p.area_m2, p.soil_type, p.soil_texture,
                           p.latitude, p.longitude, p.boundary_geojson, p.block_no, p.status, p.created_at, p.updated_at,
                           cur.treatment_id AS current_treatment_id, cur.treatment_code AS current_treatment_code,
                           cur.biochar_dose_kg_m2 AS current_biochar_dose_kg_m2
                      FROM farm.plots p
                      JOIN farm.sites s ON s.site_id = p.site_id
                      LEFT JOIN LATERAL (
                          SELECT t.treatment_id, t.treatment_code,
                                 COALESCE(a.actual_dose_kg_m2, t.biochar_dose_kg_m2) AS biochar_dose_kg_m2
                            FROM experiment.treatment_applications a
                            JOIN experiment.treatments t ON t.treatment_id = a.treatment_id
                           WHERE a.plot_id = p.plot_id AND a.effective_from <= now()
                             AND (a.effective_to IS NULL OR a.effective_to > now())
                           ORDER BY a.effective_from DESC
                           LIMIT 1
                      ) cur ON true
                    """,
                    "t.site_code, t.plot_code",
                    Map.ofEntries(
                            Map.entry("site_id", FieldType.UUID),
                            Map.entry("plot_code", FieldType.TEXT),
                            Map.entry("area_m2", FieldType.DECIMAL),
                            Map.entry("soil_type", FieldType.TEXT),
                            Map.entry("soil_texture", FieldType.TEXT),
                            Map.entry("latitude", FieldType.DECIMAL),
                            Map.entry("longitude", FieldType.DECIMAL),
                            Map.entry("boundary_geojson", FieldType.JSON),
                            Map.entry("block_no", FieldType.INTEGER),
                            Map.entry("status", FieldType.TEXT)),
                    Set.of("site_id", "plot_code", "area_m2", "soil_type", "status"),
                    Set.of("soil_texture", "latitude", "longitude", "boundary_geojson", "block_no")),
            new Definition(
                    "crops", "Cây trồng", "farm.crops", "crop_id",
                    """
                    SELECT c.crop_id, c.crop_code, c.name_vi, c.scientific_name, c.variety
                      FROM farm.crops c
                    """,
                    "t.crop_code",
                    Map.of(
                            "crop_code", FieldType.TEXT,
                            "name_vi", FieldType.TEXT,
                            "scientific_name", FieldType.TEXT,
                            "variety", FieldType.TEXT),
                    Set.of("crop_code", "name_vi"),
                    Set.of("scientific_name", "variety")),
            new Definition(
                    "crop-seasons", "Mùa vụ", "farm.crop_seasons", "crop_season_id",
                    """
                    SELECT cs.crop_season_id, cs.plot_id, p.plot_code, cs.crop_id,
                           c.crop_code, c.name_vi AS crop_name,
                           cs.season_code, cs.planted_on::text AS planted_on,
                           cs.harvested_on::text AS harvested_on, cs.planting_density, cs.notes
                      FROM farm.crop_seasons cs
                      JOIN farm.plots p ON p.plot_id = cs.plot_id
                      JOIN farm.crops c ON c.crop_id = cs.crop_id
                    """,
                    "t.planted_on DESC, t.plot_code",
                    Map.of(
                            "plot_id", FieldType.UUID,
                            "crop_id", FieldType.UUID,
                            "season_code", FieldType.TEXT,
                            "planted_on", FieldType.DATE,
                            "harvested_on", FieldType.DATE,
                            "planting_density", FieldType.DECIMAL,
                            "notes", FieldType.TEXT),
                    Set.of("plot_id", "crop_id", "season_code", "planted_on"),
                    Set.of("harvested_on", "planting_density", "notes")));

    private final JdbcTemplate jdbcTemplate;
    private final UserTransactionService transactions;
    private final JsonMapper jsonMapper;

    public JdbcFarmDao(
            JdbcTemplate jdbcTemplate,
            UserTransactionService transactions,
            JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactions = transactions;
        this.jsonMapper = jsonMapper;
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
        Definition definition = definition(resource);
        UUID entityId = parseUuid(id, "id");
        return find(definition, entityId);
    }

    @Override
    public Map<String, Object> create(String resource, UUID actorId, Map<String, Object> body) {
        Definition definition = definition(resource);
        Map<String, Object> data = normalize(definition, body);
        if ("plots".equals(resource)) {
            data.putIfAbsent("status", "ACTIVE");
        }
        validate(definition, data);
        return transactions.execute(actorId, "Tạo " + definition.name(), () -> {
            checkRules(definition, data, null);
            List<String> columns = new ArrayList<>(data.keySet());
            String sql = "INSERT INTO " + definition.table() + " (" + String.join(", ", columns)
                    + ") VALUES (" + placeholders(definition, columns) + ") RETURNING " + definition.primaryKey();
            UUID id = jdbcTemplate.queryForObject(sql, UUID.class, bindValues(columns, data));
            return find(definition, id);
        });
    }

    @Override
    public Map<String, Object> update(
            String resource, UUID actorId, String id, Map<String, Object> body) {
        Definition definition = definition(resource);
        UUID entityId = parseUuid(id, "id");
        Map<String, Object> data = normalize(definition, body);
        if (data.isEmpty()) {
            throw invalid("", "Không có trường nào để cập nhật");
        }
        return transactions.execute(actorId, "Cập nhật " + definition.name(), () -> {
            Map<String, Object> existing = find(definition, entityId);
            jdbcTemplate.queryForList(
                    "SELECT 1 FROM " + definition.table() + " WHERE " + definition.primaryKey() + " = ? FOR UPDATE",
                    entityId);
            Map<String, Object> merged = new LinkedHashMap<>(existing);
            merged.putAll(data);
            validate(definition, merged);
            checkRules(definition, merged, existing);
            List<String> columns = new ArrayList<>(data.keySet());
            List<Object> values = new ArrayList<>(java.util.Arrays.asList(bindValues(columns, data)));
            values.add(entityId);
            jdbcTemplate.update(
                    "UPDATE " + definition.table() + " SET "
                            + assignments(definition, columns) + " WHERE " + definition.primaryKey() + " = ?",
                    values.toArray());
            return find(definition, entityId);
        });
    }

    @Override
    public void delete(String resource, UUID actorId, String id) {
        Definition definition = definition(resource);
        UUID entityId = parseUuid(id, "id");
        transactions.execute(actorId, "Xóa " + definition.name(), () -> {
            find(definition, entityId);
            jdbcTemplate.update(
                    "DELETE FROM " + definition.table() + " WHERE " + definition.primaryKey() + " = ?",
                    entityId);
            return null;
        });
    }

    private Definition definition(String resource) {
        return DEFINITIONS.stream()
                .filter(item -> item.path().equals(resource))
                .findFirst()
                .orElseThrow(() -> AppException.notFound("Không tìm thấy tài nguyên farm: " + resource));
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
        StringBuilder where = new StringBuilder();
        List<Object> values = new ArrayList<>();
        Set<String> allowedFilters = switch (definition.path()) {
            case "sites" -> Set.of("page", "limit", "province", "q");
            case "plots" -> Set.of("page", "limit", "site_id", "site_code", "status", "q");
            case "crops" -> Set.of("page", "limit", "q");
            case "crop-seasons" -> Set.of("page", "limit", "plot_id", "plot_code", "crop_id");
            default -> Set.of("page", "limit");
        };
        for (String key : query.keySet()) {
            if (!allowedFilters.contains(key)) {
                throw invalid(key, "Bộ lọc không được hỗ trợ");
            }
        }
        switch (definition.path()) {
            case "sites" -> {
                addExact(query, values, where, "province", "t.province");
                addSearch(query, values, where, "q", "t.site_code", "t.name");
            }
            case "plots" -> {
                addUuid(query, values, where, "site_id", "t.site_id");
                addExact(query, values, where, "site_code", "t.site_code");
                String status = query.get("status");
                if (status != null && !status.isBlank()) {
                    if (!PLOT_STATUSES.contains(status)) {
                        throw invalid("status", "Trạng thái ô không hợp lệ");
                    }
                    addClause(values, where, "t.status = ?", status);
                }
                addSearch(query, values, where, "q", "t.plot_code");
            }
            case "crops" -> addSearch(query, values, where, "q", "t.crop_code", "t.name_vi");
            case "crop-seasons" -> {
                addUuid(query, values, where, "plot_id", "t.plot_id");
                addExact(query, values, where, "plot_code", "t.plot_code");
                addUuid(query, values, where, "crop_id", "t.crop_id");
            }
            default -> throw AppException.notFound("Không tìm thấy tài nguyên farm: " + definition.path());
        }
        return new FilterQuery(where.toString(), values);
    }

    private void checkRules(Definition definition, Map<String, Object> row, Map<String, Object> existing) {
        if ("plots".equals(definition.path()) && existing != null) {
            String status = String.valueOf(row.get("status"));
            if (Set.of("RETIRED", "INACTIVE").contains(status)
                    && !status.equals(existing.get("status"))
                    && existing.get("current_treatment_id") != null) {
                throw AppException.conflict(
                        "Ô " + existing.get("plot_code") + " đang áp dụng nghiệm thức "
                                + existing.get("current_treatment_code")
                                + "; hãy kết thúc nghiệm thức trước khi ngừng sử dụng ô");
            }
        }
        if ("crop-seasons".equals(definition.path())) {
            LocalDate planted = dateValue(row.get("planted_on"), "planted_on");
            LocalDate harvested = row.get("harvested_on") == null
                    ? null
                    : dateValue(row.get("harvested_on"), "harvested_on");
            if (harvested != null && harvested.isBefore(planted)) {
                throw invalid("harvested_on", "Ngày thu hoạch không được trước ngày trồng");
            }
            jdbcTemplate.queryForList(
                    "SELECT 1 FROM farm.plots WHERE plot_id = ? FOR UPDATE", row.get("plot_id"));
            List<Map<String, Object>> overlaps = jdbcTemplate.queryForList(
                    """
                    SELECT season_code
                      FROM farm.crop_seasons
                     WHERE plot_id = ?
                       AND crop_season_id IS DISTINCT FROM ?
                       AND daterange(planted_on, COALESCE(harvested_on, 'infinity'::date), '[]')
                           && daterange(?::date, COALESCE(?::date, 'infinity'::date), '[]')
                    """,
                    row.get("plot_id"),
                    existing == null ? null : existing.get("crop_season_id"),
                    planted,
                    harvested);
            if (!overlaps.isEmpty()) {
                throw AppException.conflict(
                        "Thời gian trùng với mùa vụ " + overlaps.getFirst().get("season_code") + " của cùng ô");
            }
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
                case DATE -> value instanceof LocalDate date ? date : LocalDate.parse(String.valueOf(value));
                case DECIMAL -> new BigDecimal(String.valueOf(value));
                case INTEGER -> new BigDecimal(String.valueOf(value)).intValueExact();
                case JSON -> normalizeGeoJson(field, value);
            };
        } catch (IllegalArgumentException | ArithmeticException | DateTimeParseException exception) {
            throw invalid(field, "Giá trị trường không hợp lệ");
        }
    }

    private Object normalizeGeoJson(String field, Object value) {
        if (!(value instanceof Map<?, ?> object) || !(object.get("type") instanceof String)) {
            throw invalid(field, "Tọa độ ranh giới phải là GeoJSON dạng object có trường type");
        }
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Không thể tuần tự hóa boundary_geojson", exception);
        }
    }

    private void validate(Definition definition, Map<String, Object> row) {
        for (String field : definition.requiredFields()) {
            if (row.get(field) == null) {
                throw invalid(field, "Trường bắt buộc");
            }
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String field = entry.getKey();
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            if (value instanceof String text) {
                if (text.isBlank() && definition.requiredFields().contains(field)) {
                    throw invalid(field, "Không được để trống");
                }
                int maxLength = field.endsWith("_code") || "plot_code".equals(field) ? 32
                        : "province".equals(field) || "district".equals(field) ? 128
                        : "name_vi".equals(field) || "scientific_name".equals(field) || "variety".equals(field)
                                || "province".equals(field) || "district".equals(field) ? 128
                        : "climate_zone".equals(field) ? 64
                        : "soil_type".equals(field) || "soil_texture".equals(field) ? 64
                        : "notes".equals(field) ? 2000
                        : "name".equals(field) ? 255
                        : Integer.MAX_VALUE;
                if (text.length() > maxLength) {
                    throw invalid(field, "Tối đa " + maxLength + " ký tự");
                }
            }
            if (value instanceof BigDecimal number) {
                validateNumber(field, number);
            }
            if (value instanceof Integer number && number < 1 && "block_no".equals(field)) {
                throw invalid(field, "Số khối phải lớn hơn hoặc bằng 1");
            }
        }
        if (row.get("status") != null && !PLOT_STATUSES.contains(String.valueOf(row.get("status")))) {
            throw invalid("status", "Trạng thái ô không hợp lệ");
        }
        if ("crop-seasons".equals(definition.path()) && row.get("planted_on") != null
                && row.get("harvested_on") != null) {
            LocalDate planted = dateValue(row.get("planted_on"), "planted_on");
            LocalDate harvested = dateValue(row.get("harvested_on"), "harvested_on");
            if (harvested.isBefore(planted)) {
                throw invalid("harvested_on", "Ngày thu hoạch không được trước ngày trồng");
            }
        }
    }

    private void validateNumber(String field, BigDecimal value) {
        BigDecimal min = null;
        BigDecimal max = null;
        switch (field) {
            case "area_m2" -> min = BigDecimal.ZERO;
            case "planting_density", "block_no" -> min = BigDecimal.ZERO;
            case "latitude" -> {
                min = BigDecimal.valueOf(-90);
                max = BigDecimal.valueOf(90);
            }
            case "longitude" -> {
                min = BigDecimal.valueOf(-180);
                max = BigDecimal.valueOf(180);
            }
        }
        if ("area_m2".equals(field) && value.signum() <= 0) {
            throw invalid(field, "Diện tích phải lớn hơn 0");
        }
        if (min != null && value.compareTo(min) < 0) {
            throw invalid(field, "Giá trị nhỏ hơn giới hạn cho phép");
        }
        if (max != null && value.compareTo(max) > 0) {
            throw invalid(field, "Giá trị lớn hơn giới hạn cho phép");
        }
    }

    private LocalDate dateValue(Object value, String field) {
        try {
            return value instanceof LocalDate date ? date : LocalDate.parse(String.valueOf(value));
        } catch (DateTimeParseException exception) {
            throw invalid(field, "Ngày phải có định dạng YYYY-MM-DD");
        }
    }

    private String placeholders(Definition definition, List<String> columns) {
        return String.join(", ", columns.stream()
                .map(column -> definition.fields().get(column) == FieldType.JSON ? "?::jsonb" : "?")
                .toList());
    }

    private String assignments(Definition definition, List<String> columns) {
        return String.join(", ", columns.stream()
                .map(column -> column + " = " + (definition.fields().get(column) == FieldType.JSON ? "?::jsonb" : "?"))
                .toList());
    }

    private Object[] bindValues(List<String> columns, Map<String, Object> data) {
        return columns.stream().map(data::get).toArray();
    }

    private Map<String, Object> mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= resultSet.getMetaData().getColumnCount(); i++) {
            String name = resultSet.getMetaData().getColumnLabel(i);
            Object value = "boundary_geojson".equals(name) ? resultSet.getString(i) : resultSet.getObject(i);
            if ("boundary_geojson".equals(name) && value != null) {
                try {
                    value = jsonMapper.readValue((String) value, Object.class);
                } catch (JacksonException exception) {
                    throw new SQLException("Không đọc được boundary_geojson từ cơ sở dữ liệu", exception);
                }
            }
            row.put(name, value);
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

    private void addUuid(
            Map<String, String> query, List<Object> values, StringBuilder where, String key, String column) {
        String value = query.get(key);
        if (value != null && !value.isBlank()) {
            addClause(values, where, column + " = ?", parseUuid(value, key));
        }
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
        addClause(values, where, "(" + expression + ")", java.util.Collections.nCopies(columns.length, value.trim()).toArray());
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
}
