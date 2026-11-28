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
public class JdbcBiocharDao implements BiocharDao {

    private enum FieldType {
        TEXT, UUID, DATE, DECIMAL, BOOLEAN, JSON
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

    private static final Set<String> FEEDSTOCK_TYPES = Set.of(
            "LITCHI_PRUNING", "LITCHI_BRANCH", "LITCHI_LEAF", "LITCHI_PEEL",
            "LITCHI_SEED", "MIXED", "OTHER");
    private static final Set<String> SAFETY_STATUSES = Set.of("PENDING", "PASSED", "FAILED");
    private static final Set<String> ENRICHMENT_TYPES = Set.of("MICROBIAL", "NUTRIENT", "COMPOST", "MIXED");
    private static final List<Definition> DEFINITIONS = List.of(
            new Definition(
                    "feedstock-batches", "Lô phụ phẩm", "biochar.feedstock_batches", "feedstock_batch_id",
                    """
                    SELECT f.feedstock_batch_id, f.batch_code, f.feedstock_type, f.source_location,
                           f.collected_on::text AS collected_on, f.mass_kg, f.moisture_pct,
                           f.pretreatment, f.notes, f.created_at,
                           COALESCE((SELECT sum(b.input_mass_kg)
                                       FROM biochar.biochar_batches b
                                      WHERE b.feedstock_batch_id = f.feedstock_batch_id), 0)
                               AS input_mass_kg_total
                      FROM biochar.feedstock_batches f
                    """,
                    "t.collected_on DESC, t.batch_code",
                    Map.ofEntries(
                            Map.entry("batch_code", FieldType.TEXT),
                            Map.entry("feedstock_type", FieldType.TEXT),
                            Map.entry("source_location", FieldType.TEXT),
                            Map.entry("collected_on", FieldType.DATE),
                            Map.entry("mass_kg", FieldType.DECIMAL),
                            Map.entry("moisture_pct", FieldType.DECIMAL),
                            Map.entry("pretreatment", FieldType.TEXT),
                            Map.entry("notes", FieldType.TEXT)),
                    Set.of("batch_code", "feedstock_type", "collected_on", "mass_kg"),
                    Set.of("source_location", "moisture_pct", "pretreatment", "notes")),
            new Definition(
                    "batches", "Lô biochar", "biochar.biochar_batches", "biochar_batch_id",
                    """
                    SELECT b.biochar_batch_id, b.batch_code, b.feedstock_batch_id,
                           f.batch_code AS feedstock_batch_code, f.collected_on::text AS collected_on,
                           b.produced_on::text AS produced_on, b.reactor_type, b.pyrolysis_temp_c,
                           b.residence_time_min, b.heating_rate_c_min, b.input_mass_kg, b.output_mass_kg,
                           b.yield_pct, b.ph, b.ec_ds_m, b.carbon_pct, b.ash_pct,
                           b.surface_area_m2_g, b.cec_cmol_kg, b.heavy_metals_mg_kg::text AS heavy_metals_mg_kg,
                           b.safety_status, b.notes, b.created_at
                      FROM biochar.biochar_batches b
                      JOIN biochar.feedstock_batches f ON f.feedstock_batch_id = b.feedstock_batch_id
                    """,
                    "t.produced_on DESC, t.batch_code",
                    Map.ofEntries(
                            Map.entry("batch_code", FieldType.TEXT),
                            Map.entry("feedstock_batch_id", FieldType.UUID),
                            Map.entry("produced_on", FieldType.DATE),
                            Map.entry("reactor_type", FieldType.TEXT),
                            Map.entry("pyrolysis_temp_c", FieldType.DECIMAL),
                            Map.entry("residence_time_min", FieldType.DECIMAL),
                            Map.entry("heating_rate_c_min", FieldType.DECIMAL),
                            Map.entry("input_mass_kg", FieldType.DECIMAL),
                            Map.entry("output_mass_kg", FieldType.DECIMAL),
                            Map.entry("ph", FieldType.DECIMAL),
                            Map.entry("ec_ds_m", FieldType.DECIMAL),
                            Map.entry("carbon_pct", FieldType.DECIMAL),
                            Map.entry("ash_pct", FieldType.DECIMAL),
                            Map.entry("surface_area_m2_g", FieldType.DECIMAL),
                            Map.entry("cec_cmol_kg", FieldType.DECIMAL),
                            Map.entry("heavy_metals_mg_kg", FieldType.JSON),
                            Map.entry("safety_status", FieldType.TEXT),
                            Map.entry("notes", FieldType.TEXT)),
                    Set.of("batch_code", "feedstock_batch_id", "produced_on"),
                    Set.of("reactor_type", "pyrolysis_temp_c", "residence_time_min", "heating_rate_c_min",
                            "input_mass_kg", "output_mass_kg", "ph", "ec_ds_m", "carbon_pct", "ash_pct",
                            "surface_area_m2_g", "cec_cmol_kg", "heavy_metals_mg_kg", "notes")),
            new Definition(
                    "enrichment-batches", "Lô làm giàu", "biochar.enrichment_batches", "enrichment_batch_id",
                    """
                    SELECT eb.enrichment_batch_id, eb.batch_code, eb.biochar_batch_id,
                           b.batch_code AS biochar_batch_code, eb.enrichment_type,
                           eb.microbial_formula, eb.nutrient_formula, eb.ratio_desc,
                           eb.started_on::text AS started_on, eb.finished_on::text AS finished_on,
                           eb.incubation_days, eb.notes
                      FROM biochar.enrichment_batches eb
                      JOIN biochar.biochar_batches b ON b.biochar_batch_id = eb.biochar_batch_id
                    """,
                    "t.started_on DESC, t.batch_code",
                    Map.ofEntries(
                            Map.entry("batch_code", FieldType.TEXT),
                            Map.entry("biochar_batch_id", FieldType.UUID),
                            Map.entry("enrichment_type", FieldType.TEXT),
                            Map.entry("microbial_formula", FieldType.TEXT),
                            Map.entry("nutrient_formula", FieldType.TEXT),
                            Map.entry("ratio_desc", FieldType.TEXT),
                            Map.entry("started_on", FieldType.DATE),
                            Map.entry("finished_on", FieldType.DATE),
                            Map.entry("notes", FieldType.TEXT)),
                    Set.of("batch_code", "biochar_batch_id", "enrichment_type", "started_on"),
                    Set.of("microbial_formula", "nutrient_formula", "ratio_desc", "finished_on", "notes")),
            new Definition(
                    "enrichment-results", "Kết quả làm giàu", "biochar.enrichment_results",
                    "enrichment_result_id",
                    """
                    SELECT r.enrichment_result_id, r.enrichment_batch_id, eb.batch_code AS batch_code,
                           r.parameter_code, r.value, r.unit, r.measured_on::text AS measured_on,
                           r.method, r.pass_flag
                      FROM biochar.enrichment_results r
                      JOIN biochar.enrichment_batches eb ON eb.enrichment_batch_id = r.enrichment_batch_id
                    """,
                    "t.measured_on DESC, t.parameter_code",
                    Map.ofEntries(
                            Map.entry("enrichment_batch_id", FieldType.UUID),
                            Map.entry("parameter_code", FieldType.TEXT),
                            Map.entry("value", FieldType.DECIMAL),
                            Map.entry("unit", FieldType.TEXT),
                            Map.entry("measured_on", FieldType.DATE),
                            Map.entry("method", FieldType.TEXT),
                            Map.entry("pass_flag", FieldType.BOOLEAN)),
                    Set.of("enrichment_batch_id", "parameter_code", "value", "unit", "measured_on"),
                    Set.of("method", "pass_flag")));

    private final JdbcTemplate jdbcTemplate;
    private final UserTransactionService transactions;
    private final JsonMapper jsonMapper;

    public JdbcBiocharDao(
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
        return find(definition(resource), parseUuid(id, "id"));
    }

    @Override
    public Map<String, Object> create(String resource, UUID actorId, Map<String, Object> body) {
        Definition definition = definition(resource);
        Map<String, Object> data = normalize(definition, body);
        if ("feedstock-batches".equals(resource)) {
            data.putIfAbsent("feedstock_type", "LITCHI_PRUNING");
        } else if ("batches".equals(resource)) {
            data.putIfAbsent("safety_status", "PENDING");
        }
        validate(definition, data);
        return transactions.execute(actorId, "Tạo " + definition.name(), () -> {
            checkRules(definition, data, null);
            List<String> columns = new ArrayList<>(data.keySet());
            String sql = "INSERT INTO " + definition.table() + " (" + String.join(", ", columns)
                    + ") VALUES (" + placeholders(definition, columns) + ") RETURNING " + definition.primaryKey();
            UUID id = jdbcTemplate.queryForObject(sql, UUID.class, data.values().toArray());
            return find(definition, id);
        });
    }

    @Override
    public Map<String, Object> update(String resource, UUID actorId, String id, Map<String, Object> body) {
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
            List<Object> values = new ArrayList<>(data.values());
            values.add(entityId);
            jdbcTemplate.update(
                    "UPDATE " + definition.table() + " SET " + assignments(definition, columns)
                            + " WHERE " + definition.primaryKey() + " = ?",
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

    @Override
    public Map<String, Object> traceBatch(String id) {
        UUID batchId = parseUuid(id, "id");
        Map<String, Object> batch = find(definition("batches"), batchId);
        UUID feedstockId = (UUID) batch.get("feedstock_batch_id");
        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("feedstock", find(definition("feedstock-batches"), feedstockId));
        trace.put("biochar", batch);
        trace.put("enrichments", jdbcTemplate.query(
                """
                SELECT eb.enrichment_batch_id, eb.batch_code, eb.biochar_batch_id, eb.enrichment_type,
                       eb.microbial_formula, eb.nutrient_formula, eb.ratio_desc,
                       eb.started_on::text AS started_on, eb.finished_on::text AS finished_on,
                       eb.incubation_days, eb.notes
                  FROM biochar.enrichment_batches eb
                 WHERE eb.biochar_batch_id = ?
                 ORDER BY eb.started_on, eb.batch_code
                """,
                this::mapRow,
                batchId));
        trace.put("enrichment_results", jdbcTemplate.query(
                """
                SELECT r.enrichment_result_id, r.enrichment_batch_id, r.parameter_code, r.value,
                       r.unit, r.measured_on::text AS measured_on, r.method, r.pass_flag
                  FROM biochar.enrichment_results r
                  JOIN biochar.enrichment_batches eb ON eb.enrichment_batch_id = r.enrichment_batch_id
                 WHERE eb.biochar_batch_id = ?
                 ORDER BY r.measured_on, r.parameter_code
                """,
                this::mapRow,
                batchId));
        trace.put("treatments", jdbcTemplate.query(
                """
                SELECT DISTINCT t.treatment_id, t.experiment_id, e.experiment_code,
                       t.treatment_code, t.name, t.control_flag, t.biochar_dose_kg_m2,
                       t.biochar_batch_id, t.enrichment_batch_id
                  FROM experiment.treatments t
                  JOIN experiment.experiments e ON e.experiment_id = t.experiment_id
                 WHERE t.biochar_batch_id = ?
                    OR t.enrichment_batch_id IN (
                        SELECT enrichment_batch_id
                          FROM biochar.enrichment_batches
                         WHERE biochar_batch_id = ?
                    )
                 ORDER BY e.experiment_code, t.treatment_code
                """,
                this::mapRow,
                batchId,
                batchId));
        trace.put("applications", applicationsForBatch(batchId));
        return trace;
    }

    @Override
    public Map<String, Object> traceEnrichmentBatch(String id) {
        UUID enrichmentId = parseUuid(id, "id");
        Map<String, Object> enrichment = find(definition("enrichment-batches"), enrichmentId);
        UUID batchId = (UUID) enrichment.get("biochar_batch_id");
        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("feedstock", find(
                definition("feedstock-batches"),
                (UUID) find(definition("batches"), batchId).get("feedstock_batch_id")));
        trace.put("biochar", find(definition("batches"), batchId));
        trace.put("enrichment", enrichment);
        trace.put("results", jdbcTemplate.query(
                """
                SELECT r.enrichment_result_id, r.enrichment_batch_id, r.parameter_code, r.value,
                       r.unit, r.measured_on::text AS measured_on, r.method, r.pass_flag
                  FROM biochar.enrichment_results r
                 WHERE r.enrichment_batch_id = ?
                 ORDER BY r.measured_on, r.parameter_code
                """,
                this::mapRow,
                enrichmentId));
        trace.put("treatments", jdbcTemplate.query(
                """
                SELECT t.treatment_id, t.experiment_id, e.experiment_code,
                       t.treatment_code, t.name, t.control_flag, t.biochar_dose_kg_m2,
                       t.biochar_batch_id, t.enrichment_batch_id
                  FROM experiment.treatments t
                  JOIN experiment.experiments e ON e.experiment_id = t.experiment_id
                 WHERE t.enrichment_batch_id = ?
                 ORDER BY e.experiment_code, t.treatment_code
                """,
                this::mapRow,
                enrichmentId));
        trace.put("applications", jdbcTemplate.query(
                """
                SELECT a.application_id, a.treatment_id, t.treatment_code,
                       a.plot_id, p.plot_code, a.crop_season_id, a.applied_on::text AS applied_on,
                       a.effective_from, a.effective_to, a.actual_dose_kg_m2, a.replicate_no
                  FROM experiment.treatment_applications a
                  JOIN experiment.treatments t ON t.treatment_id = a.treatment_id
                  JOIN farm.plots p ON p.plot_id = a.plot_id
                 WHERE t.enrichment_batch_id = ?
                 ORDER BY a.effective_from, p.plot_code
                """,
                this::mapRow,
                enrichmentId));
        return trace;
    }

    private List<Map<String, Object>> applicationsForBatch(UUID batchId) {
        return jdbcTemplate.query(
                """
                SELECT a.application_id, a.treatment_id, t.treatment_code,
                       a.plot_id, p.plot_code, a.crop_season_id, a.applied_on::text AS applied_on,
                       a.effective_from, a.effective_to, a.actual_dose_kg_m2, a.replicate_no
                  FROM experiment.treatment_applications a
                  JOIN experiment.treatments t ON t.treatment_id = a.treatment_id
                  JOIN farm.plots p ON p.plot_id = a.plot_id
                 WHERE t.biochar_batch_id = ?
                    OR t.enrichment_batch_id IN (
                        SELECT enrichment_batch_id
                          FROM biochar.enrichment_batches
                         WHERE biochar_batch_id = ?
                    )
                 ORDER BY a.effective_from, p.plot_code
                """,
                this::mapRow,
                batchId,
                batchId);
    }

    private Definition definition(String resource) {
        return DEFINITIONS.stream()
                .filter(item -> item.path().equals(resource))
                .findFirst()
                .orElseThrow(() -> AppException.notFound("Không tìm thấy tài nguyên biochar: " + resource));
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
            case "feedstock-batches" -> Set.of("page", "limit", "feedstock_type", "q");
            case "batches" -> Set.of("page", "limit", "feedstock_batch_id", "safety_status", "q");
            case "enrichment-batches" -> Set.of("page", "limit", "biochar_batch_id", "enrichment_type");
            case "enrichment-results" -> Set.of("page", "limit", "enrichment_batch_id", "parameter_code");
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
            case "feedstock-batches" -> {
                addEnum(query, values, where, "feedstock_type", "t.feedstock_type", FEEDSTOCK_TYPES);
                addSearch(query, values, where, "q", "t.batch_code", "t.source_location");
            }
            case "batches" -> {
                addUuid(query, values, where, "feedstock_batch_id", "t.feedstock_batch_id");
                addEnum(query, values, where, "safety_status", "t.safety_status", SAFETY_STATUSES);
                addSearch(query, values, where, "q", "t.batch_code");
            }
            case "enrichment-batches" -> {
                addUuid(query, values, where, "biochar_batch_id", "t.biochar_batch_id");
                addEnum(query, values, where, "enrichment_type", "t.enrichment_type", ENRICHMENT_TYPES);
            }
            case "enrichment-results" -> {
                addUuid(query, values, where, "enrichment_batch_id", "t.enrichment_batch_id");
                addExact(query, values, where, "parameter_code", "t.parameter_code");
            }
            default -> throw AppException.notFound("Không tìm thấy tài nguyên biochar: " + definition.path());
        }
        return new FilterQuery(where.toString(), values);
    }

    private void checkRules(Definition definition, Map<String, Object> row, Map<String, Object> existing) {
        switch (definition.path()) {
            case "feedstock-batches" -> {
                if (existing != null) {
                    UUID feedstockId = (UUID) existing.get("feedstock_batch_id");
                    List<BigDecimal> values = jdbcTemplate.query(
                            "SELECT mass_kg FROM biochar.feedstock_batches WHERE feedstock_batch_id = ? FOR UPDATE",
                            (rs, rowNumber) -> rs.getBigDecimal("mass_kg"),
                            feedstockId);
                    if (values.isEmpty()) {
                        throw AppException.notFound("Lô phụ phẩm không tồn tại");
                    }
                    BigDecimal usedMass = jdbcTemplate.queryForObject(
                            "SELECT COALESCE(sum(input_mass_kg), 0) FROM biochar.biochar_batches WHERE feedstock_batch_id = ?",
                            BigDecimal.class,
                            feedstockId);
                    if (usedMass != null && usedMass.compareTo((BigDecimal) row.get("mass_kg")) > 0) {
                        throw AppException.conflict("Khối lượng lô phụ phẩm không thể nhỏ hơn lượng đã đưa vào lò");
                    }
                }
            }
            case "batches" -> checkBiocharBatchRules(row, existing);
            case "enrichment-batches" -> checkEnrichmentBatchRules(row);
            case "enrichment-results" -> {
                if (existing == null) {
                    requireExists(
                            "SELECT 1 FROM biochar.enrichment_batches WHERE enrichment_batch_id = ?",
                            (UUID) row.get("enrichment_batch_id"),
                            "Lô làm giàu không tồn tại");
                }
            }
            default -> throw AppException.notFound("Không tìm thấy tài nguyên biochar: " + definition.path());
        }
    }

    private void checkBiocharBatchRules(Map<String, Object> row, Map<String, Object> existing) {
        UUID feedstockId = (UUID) row.get("feedstock_batch_id");
        List<Map<String, Object>> feedstock = jdbcTemplate.queryForList(
                """
                SELECT collected_on, mass_kg
                  FROM biochar.feedstock_batches
                 WHERE feedstock_batch_id = ?
                 FOR UPDATE
                """,
                feedstockId);
        if (feedstock.isEmpty()) {
            throw AppException.notFound("Lô phụ phẩm không tồn tại");
        }
        Map<String, Object> source = feedstock.getFirst();
        LocalDate collectedOn = dateValue(source.get("collected_on"), "collected_on");
        LocalDate producedOn = dateValue(row.get("produced_on"), "produced_on");
        if (producedOn.isBefore(collectedOn)) {
            throw invalid("produced_on", "Ngày nhiệt phân không được trước ngày thu gom phụ phẩm");
        }
        BigDecimal inputMass = (BigDecimal) row.get("input_mass_kg");
        BigDecimal outputMass = (BigDecimal) row.get("output_mass_kg");
        if (inputMass != null && outputMass != null && outputMass.compareTo(inputMass) > 0) {
            throw invalid("output_mass_kg", "Khối lượng biochar đầu ra không được vượt khối lượng đầu vào");
        }
        if (inputMass != null) {
            BigDecimal previousInput = jdbcTemplate.queryForObject(
                    """
                    SELECT COALESCE(sum(input_mass_kg), 0)
                      FROM biochar.biochar_batches
                     WHERE feedstock_batch_id = ?
                       AND biochar_batch_id IS DISTINCT FROM ?
                    """,
                    BigDecimal.class,
                    feedstockId,
                    existing == null ? null : existing.get("biochar_batch_id"));
            BigDecimal totalInput = (previousInput == null ? BigDecimal.ZERO : previousInput).add(inputMass);
            if (totalInput.compareTo((BigDecimal) source.get("mass_kg")) > 0) {
                throw AppException.conflict("Tổng khối lượng đưa vào lò vượt khối lượng của lô phụ phẩm");
            }
        }
    }

    private void checkEnrichmentBatchRules(Map<String, Object> row) {
        UUID biocharId = (UUID) row.get("biochar_batch_id");
        List<Map<String, Object>> batches = jdbcTemplate.queryForList(
                """
                SELECT b.produced_on, b.safety_status
                  FROM biochar.biochar_batches b
                 WHERE b.biochar_batch_id = ?
                 FOR UPDATE
                """,
                biocharId);
        if (batches.isEmpty()) {
            throw AppException.notFound("Lô biochar không tồn tại");
        }
        Map<String, Object> batch = batches.getFirst();
        if ("FAILED".equals(batch.get("safety_status"))) {
            throw AppException.conflict("Không thể làm giàu lô biochar không đạt an toàn");
        }
        LocalDate producedOn = dateValue(batch.get("produced_on"), "produced_on");
        LocalDate startedOn = dateValue(row.get("started_on"), "started_on");
        LocalDate finishedOn = row.get("finished_on") == null
                ? null
                : dateValue(row.get("finished_on"), "finished_on");
        if (startedOn.isBefore(producedOn)) {
            throw invalid("started_on", "Ngày làm giàu không được trước ngày sản xuất biochar");
        }
        if (finishedOn != null && finishedOn.isBefore(startedOn)) {
            throw invalid("finished_on", "Ngày hoàn tất không được trước ngày bắt đầu làm giàu");
        }
        if ("MICROBIAL".equals(row.get("enrichment_type"))
                && isBlank(row.get("microbial_formula"))) {
            throw invalid("microbial_formula", "Làm giàu vi sinh phải ghi chủng hoặc chế phẩm vi sinh");
        }
        if ("NUTRIENT".equals(row.get("enrichment_type"))
                && isBlank(row.get("nutrient_formula"))) {
            throw invalid("nutrient_formula", "Làm giàu dinh dưỡng phải ghi công thức");
        }
    }

    private void requireExists(String sql, UUID id, String message) {
        List<Integer> rows = jdbcTemplate.query(sql, (rs, rowNumber) -> 1, id);
        if (rows.isEmpty()) {
            throw AppException.notFound(message);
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
                case BOOLEAN -> {
                    if (!(value instanceof Boolean bool)) {
                        throw invalid(field, "Phải là true hoặc false");
                    }
                    yield bool;
                }
                case JSON -> normalizeJson(field, value);
            };
        } catch (IllegalArgumentException | ArithmeticException | DateTimeParseException exception) {
            throw invalid(field, "Giá trị trường không hợp lệ");
        }
    }

    private String normalizeJson(String field, Object value) {
        if (!(value instanceof Map<?, ?> map) || map.isEmpty()) {
            throw invalid(field, "Phải là object JSON không rỗng");
        }
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Không thể tuần tự hóa " + field, exception);
        }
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
                    : "feedstock_type".equals(field) || "enrichment_type".equals(field) ? 32
                    : "source_location".equals(field) || "pretreatment".equals(field)
                            || "microbial_formula".equals(field) || "nutrient_formula".equals(field)
                            || "ratio_desc".equals(field) || "method".equals(field) ? 255
                    : "reactor_type".equals(field) ? 64
                    : "parameter_code".equals(field) ? 32
                    : "unit".equals(field) ? 32
                    : Integer.MAX_VALUE;
            if (text.length() > maxLength) {
                throw invalid(field, "Tối đa " + maxLength + " ký tự");
            }
        }
        switch (definition.path()) {
            case "feedstock-batches" -> {
                if (!FEEDSTOCK_TYPES.contains(String.valueOf(row.get("feedstock_type")))) {
                    throw invalid("feedstock_type", "Loại phụ phẩm không hợp lệ");
                }
                requirePositive("mass_kg", (BigDecimal) row.get("mass_kg"));
                validateRange("moisture_pct", (BigDecimal) row.get("moisture_pct"),
                        BigDecimal.ZERO, BigDecimal.valueOf(100));
            }
            case "batches" -> {
                if (!SAFETY_STATUSES.contains(String.valueOf(row.get("safety_status")))) {
                    throw invalid("safety_status", "Trạng thái an toàn không hợp lệ");
                }
                validateRange("pyrolysis_temp_c", (BigDecimal) row.get("pyrolysis_temp_c"),
                        BigDecimal.valueOf(200), BigDecimal.valueOf(1000));
                requirePositiveIfSet("residence_time_min", (BigDecimal) row.get("residence_time_min"));
                requirePositiveIfSet("input_mass_kg", (BigDecimal) row.get("input_mass_kg"));
                validateMinimum("output_mass_kg", (BigDecimal) row.get("output_mass_kg"), BigDecimal.ZERO);
                validateRange("ph", (BigDecimal) row.get("ph"), BigDecimal.ZERO, BigDecimal.valueOf(14));
                validateRange("carbon_pct", (BigDecimal) row.get("carbon_pct"),
                        BigDecimal.ZERO, BigDecimal.valueOf(100));
                validateRange("ash_pct", (BigDecimal) row.get("ash_pct"),
                        BigDecimal.ZERO, BigDecimal.valueOf(100));
                validateRequiredOutputMass(row);
                if ("PASSED".equals(row.get("safety_status"))
                        && !hasHeavyMetalResults(row.get("heavy_metals_mg_kg"))) {
                    throw invalid("heavy_metals_mg_kg", "Cần có kết quả kim loại nặng để kết luận lô biochar đạt");
                }
            }
            case "enrichment-batches" -> {
                if (!ENRICHMENT_TYPES.contains(String.valueOf(row.get("enrichment_type")))) {
                    throw invalid("enrichment_type", "Loại làm giàu không hợp lệ");
                }
                if ("MICROBIAL".equals(row.get("enrichment_type")) && isBlank(row.get("microbial_formula"))) {
                    throw invalid("microbial_formula", "Làm giàu vi sinh phải ghi chủng hoặc chế phẩm vi sinh");
                }
                if ("NUTRIENT".equals(row.get("enrichment_type")) && isBlank(row.get("nutrient_formula"))) {
                    throw invalid("nutrient_formula", "Làm giàu dinh dưỡng phải ghi công thức");
                }
            }
            case "enrichment-results" -> {
            }
            default -> throw AppException.notFound("Không tìm thấy tài nguyên biochar: " + definition.path());
        }
    }

    private void validateRequiredOutputMass(Map<String, Object> row) {
        BigDecimal input = (BigDecimal) row.get("input_mass_kg");
        BigDecimal output = (BigDecimal) row.get("output_mass_kg");
        if (input != null && output != null && output.compareTo(input) > 0) {
            throw invalid("output_mass_kg", "Khối lượng biochar đầu ra không được vượt khối lượng đầu vào");
        }
    }

    private void requirePositive(String field, BigDecimal value) {
        if (value.signum() <= 0) {
            throw invalid(field, "Giá trị phải lớn hơn 0");
        }
    }

    private void requirePositiveIfSet(String field, BigDecimal value) {
        if (value != null && value.signum() <= 0) {
            throw invalid(field, "Giá trị phải lớn hơn 0");
        }
    }

    private void validateMinimum(String field, BigDecimal value, BigDecimal min) {
        if (value != null && value.compareTo(min) < 0) {
            throw invalid(field, "Giá trị nhỏ hơn giới hạn cho phép");
        }
    }

    private void validateRange(String field, BigDecimal value, BigDecimal min, BigDecimal max) {
        if (value != null && (value.compareTo(min) < 0 || value.compareTo(max) > 0)) {
            throw invalid(field, "Giá trị nằm ngoài giới hạn cho phép");
        }
    }

    private boolean hasHeavyMetalResults(Object value) {
        if (value instanceof Map<?, ?> map) {
            return !map.isEmpty();
        }
        if (value instanceof String text) {
            try {
                Object decoded = jsonMapper.readValue(text, Object.class);
                return decoded instanceof Map<?, ?> map && !map.isEmpty();
            } catch (JacksonException exception) {
                throw new IllegalStateException("Không thể đọc heavy_metals_mg_kg", exception);
            }
        }
        return false;
    }

    private boolean isBlank(Object value) {
        return value == null || String.valueOf(value).isBlank();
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

    private Map<String, Object> mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= resultSet.getMetaData().getColumnCount(); i++) {
            String name = resultSet.getMetaData().getColumnLabel(i);
            Object value = resultSet.getObject(i);
            if ("heavy_metals_mg_kg".equals(name) && value != null) {
                try {
                    value = jsonMapper.readValue(resultSet.getString(i), Object.class);
                } catch (JacksonException exception) {
                    throw new SQLException("Không đọc được heavy_metals_mg_kg từ cơ sở dữ liệu", exception);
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

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw invalid(field, "Phải là UUID hợp lệ");
        }
    }

    private LocalDate dateValue(Object value, String field) {
        try {
            return value instanceof LocalDate date ? date : LocalDate.parse(String.valueOf(value));
        } catch (DateTimeParseException exception) {
            throw invalid(field, "Ngày phải có định dạng YYYY-MM-DD");
        }
    }

    private AppException invalid(String field, String message) {
        return new AppException(400, "VALIDATION_ERROR", message, List.of(new ErrorDetail(field, message)));
    }
}
