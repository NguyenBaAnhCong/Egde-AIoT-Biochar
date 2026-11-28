package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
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
import vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;

@Repository
public class JdbcExperimentDao implements ExperimentDao {

    private enum FieldType {
        TEXT, UUID, DATE, INSTANT, DECIMAL, INTEGER, BOOLEAN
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

    private static final Set<String> EXPERIMENT_STATUSES =
            Set.of("PLANNED", "RUNNING", "COMPLETED", "CANCELLED");
    private static final Set<String> DESIGN_TYPES =
            Set.of("CRD", "RCBD", "SPLIT_PLOT", "FACTORIAL", "OBSERVATIONAL");
    private static final List<Definition> DEFINITIONS = List.of(
            new Definition(
                    "experiments", "Thí nghiệm", "experiment.experiments", "experiment_id",
                    """
                    SELECT e.experiment_id, e.site_id, s.site_code, e.experiment_code, e.title,
                           e.design_type, e.replicates, e.started_on::text AS started_on,
                           e.ended_on::text AS ended_on, e.principal_investigator, e.status,
                           e.objective, e.created_at, e.updated_at,
                           (SELECT count(*) FROM experiment.treatments t
                             WHERE t.experiment_id = e.experiment_id) AS treatment_count,
                           (SELECT count(DISTINCT a.plot_id)
                              FROM experiment.treatment_applications a
                              JOIN experiment.treatments t ON t.treatment_id = a.treatment_id
                             WHERE t.experiment_id = e.experiment_id) AS plot_count
                      FROM experiment.experiments e
                      JOIN farm.sites s ON s.site_id = e.site_id
                    """,
                    "t.started_on DESC, t.experiment_code",
                    Map.ofEntries(
                            Map.entry("site_id", FieldType.UUID),
                            Map.entry("experiment_code", FieldType.TEXT),
                            Map.entry("title", FieldType.TEXT),
                            Map.entry("design_type", FieldType.TEXT),
                            Map.entry("replicates", FieldType.INTEGER),
                            Map.entry("started_on", FieldType.DATE),
                            Map.entry("ended_on", FieldType.DATE),
                            Map.entry("principal_investigator", FieldType.UUID),
                            Map.entry("status", FieldType.TEXT),
                            Map.entry("objective", FieldType.TEXT)),
                    Set.of("site_id", "experiment_code", "title", "started_on"),
                    Set.of("ended_on", "principal_investigator", "objective")),
            new Definition(
                    "treatments", "Nghiệm thức", "experiment.treatments", "treatment_id",
                    """
                    SELECT t.*, e.experiment_code,
                           bb.batch_code AS biochar_batch_code,
                           eb.batch_code AS enrichment_batch_code
                      FROM experiment.treatments t
                      JOIN experiment.experiments e ON e.experiment_id = t.experiment_id
                      LEFT JOIN biochar.biochar_batches bb ON bb.biochar_batch_id = t.biochar_batch_id
                      LEFT JOIN biochar.enrichment_batches eb ON eb.enrichment_batch_id = t.enrichment_batch_id
                    """,
                    "t.experiment_code, t.treatment_code",
                    Map.ofEntries(
                            Map.entry("experiment_id", FieldType.UUID),
                            Map.entry("treatment_code", FieldType.TEXT),
                            Map.entry("name", FieldType.TEXT),
                            Map.entry("biochar_dose_kg_m2", FieldType.DECIMAL),
                            Map.entry("biochar_batch_id", FieldType.UUID),
                            Map.entry("enrichment_batch_id", FieldType.UUID),
                            Map.entry("microbial_formula", FieldType.TEXT),
                            Map.entry("fertilizer_desc", FieldType.TEXT),
                            Map.entry("control_flag", FieldType.BOOLEAN),
                            Map.entry("description", FieldType.TEXT)),
                    Set.of("experiment_id", "treatment_code", "name"),
                    Set.of("biochar_batch_id", "enrichment_batch_id", "microbial_formula",
                            "fertilizer_desc", "description")),
            new Definition(
                    "treatment-applications", "Lần áp dụng nghiệm thức",
                    "experiment.treatment_applications", "application_id",
                    """
                    SELECT a.*, p.plot_code, t.treatment_code, e.experiment_id, e.experiment_code,
                           cs.season_code
                      FROM experiment.treatment_applications a
                      JOIN farm.plots p ON p.plot_id = a.plot_id
                      JOIN experiment.treatments t ON t.treatment_id = a.treatment_id
                      JOIN experiment.experiments e ON e.experiment_id = t.experiment_id
                      LEFT JOIN farm.crop_seasons cs ON cs.crop_season_id = a.crop_season_id
                    """,
                    "t.effective_from DESC, t.plot_code",
                    Map.ofEntries(
                            Map.entry("treatment_id", FieldType.UUID),
                            Map.entry("plot_id", FieldType.UUID),
                            Map.entry("crop_season_id", FieldType.UUID),
                            Map.entry("replicate_no", FieldType.INTEGER),
                            Map.entry("applied_on", FieldType.DATE),
                            Map.entry("effective_from", FieldType.INSTANT),
                            Map.entry("effective_to", FieldType.INSTANT),
                            Map.entry("actual_dose_kg_m2", FieldType.DECIMAL),
                            Map.entry("applied_by", FieldType.UUID),
                            Map.entry("notes", FieldType.TEXT)),
                    Set.of("treatment_id", "plot_id", "replicate_no", "applied_on", "effective_from"),
                    Set.of("crop_season_id", "effective_to", "actual_dose_kg_m2", "applied_by", "notes")),
            new Definition(
                    "growth-stages", "Giai đoạn sinh trưởng", "experiment.growth_stages", "growth_stage_id",
                    """
                    SELECT gs.*
                      FROM experiment.growth_stages gs
                    """,
                    "t.crop_id, t.stage_order",
                    Map.ofEntries(
                            Map.entry("crop_id", FieldType.UUID),
                            Map.entry("stage_code", FieldType.TEXT),
                            Map.entry("name_vi", FieldType.TEXT),
                            Map.entry("stage_order", FieldType.INTEGER),
                            Map.entry("typical_days_from_planting", FieldType.INTEGER)),
                    Set.of("crop_id", "stage_code", "name_vi", "stage_order"),
                    Set.of("typical_days_from_planting")),
            new Definition(
                    "plot-growth-stages", "Giai đoạn sinh trưởng thực tế",
                    "experiment.plot_growth_stages", "plot_growth_stage_id",
                    """
                    SELECT pgs.*, cs.plot_id, p.plot_code, cs.season_code,
                           gs.stage_code, gs.name_vi AS stage_name
                      FROM experiment.plot_growth_stages pgs
                      JOIN farm.crop_seasons cs ON cs.crop_season_id = pgs.crop_season_id
                      JOIN farm.plots p ON p.plot_id = cs.plot_id
                      JOIN experiment.growth_stages gs ON gs.growth_stage_id = pgs.growth_stage_id
                    """,
                    "t.started_at DESC, t.plot_code",
                    Map.ofEntries(
                            Map.entry("crop_season_id", FieldType.UUID),
                            Map.entry("growth_stage_id", FieldType.UUID),
                            Map.entry("started_at", FieldType.INSTANT),
                            Map.entry("ended_at", FieldType.INSTANT),
                            Map.entry("observed_by", FieldType.UUID)),
                    Set.of("crop_season_id", "growth_stage_id", "started_at"),
                    Set.of("ended_at", "observed_by")));

    private final JdbcTemplate jdbcTemplate;
    private final UserTransactionService transactions;

    public JdbcExperimentDao(JdbcTemplate jdbcTemplate, UserTransactionService transactions) {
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
        Definition definition = definition(resource);
        return find(definition, parseUuid(id, "id"));
    }

    @Override
    public Map<String, Object> summary(String id) {
        UUID experimentId = parseUuid(id, "id");
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("experiment", find(definition("experiments"), experimentId));
        summary.put("treatments", jdbcTemplate.queryForList(
                """
                SELECT t.treatment_id, t.treatment_code, t.name, t.control_flag,
                       t.biochar_dose_kg_m2, bb.batch_code AS biochar_batch_code,
                       eb.batch_code AS enrichment_batch_code,
                       count(DISTINCT a.plot_id) AS plot_count,
                       count(a.application_id) AS application_count,
                       count(DISTINCT a.plot_id) FILTER (
                           WHERE a.effective_from <= now()
                             AND (a.effective_to IS NULL OR a.effective_to > now())
                       ) AS active_plot_count,
                       avg(COALESCE(a.actual_dose_kg_m2, t.biochar_dose_kg_m2))
                           FILTER (WHERE a.application_id IS NOT NULL)
                           AS average_actual_dose_kg_m2
                  FROM experiment.treatments t
                  LEFT JOIN biochar.biochar_batches bb ON bb.biochar_batch_id = t.biochar_batch_id
                  LEFT JOIN biochar.enrichment_batches eb ON eb.enrichment_batch_id = t.enrichment_batch_id
                  LEFT JOIN experiment.treatment_applications a ON a.treatment_id = t.treatment_id
                 WHERE t.experiment_id = ?
                 GROUP BY t.treatment_id, t.treatment_code, t.name, t.control_flag,
                          t.biochar_dose_kg_m2, bb.batch_code, eb.batch_code
                 ORDER BY t.treatment_code
                """,
                experimentId));
        return summary;
    }

    @Override
    public Map<String, Object> create(String resource, UUID actorId, Map<String, Object> body) {
        Definition definition = definition(resource);
        Map<String, Object> data = normalize(definition, body);
        if ("experiments".equals(resource)) {
            data.putIfAbsent("design_type", "RCBD");
            data.putIfAbsent("replicates", 3);
            data.putIfAbsent("status", "PLANNED");
        } else if ("treatments".equals(resource)) {
            data.putIfAbsent("biochar_dose_kg_m2", BigDecimal.ZERO);
            data.putIfAbsent("control_flag", false);
        } else if ("treatment-applications".equals(resource)) {
            data.putIfAbsent("replicate_no", 1);
            data.putIfAbsent("effective_from", defaultEffectiveFrom(data.get("applied_on")));
            data.putIfAbsent("applied_by", actorId);
        } else if ("plot-growth-stages".equals(resource)) {
            data.putIfAbsent("observed_by", actorId);
        }
        validate(definition, data);
        return transactions.execute(actorId, "Tạo " + definition.name(), () -> {
            checkRules(definition, data, null);
            List<String> columns = new ArrayList<>(data.keySet());
            String sql = "INSERT INTO " + definition.table() + " (" + String.join(", ", columns)
                    + ") VALUES (" + placeholders(columns) + ") RETURNING " + definition.primaryKey();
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
                    "UPDATE " + definition.table() + " SET " + assignments(columns)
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

    private Definition definition(String resource) {
        return DEFINITIONS.stream()
                .filter(item -> item.path().equals(resource))
                .findFirst()
                .orElseThrow(() -> AppException.notFound("Không tìm thấy tài nguyên experiment: " + resource));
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
        Set<String> allowed = switch (definition.path()) {
            case "experiments" -> Set.of("page", "limit", "site_id", "status", "q");
            case "treatments" -> Set.of("page", "limit", "experiment_id", "experiment_code", "control_flag");
            case "treatment-applications" -> Set.of(
                    "page", "limit", "plot_id", "plot_code", "treatment_id", "experiment_id", "active");
            case "growth-stages" -> Set.of("page", "limit", "crop_id");
            case "plot-growth-stages" -> Set.of("page", "limit", "crop_season_id", "plot_id");
            default -> Set.of("page", "limit");
        };
        for (String key : query.keySet()) {
            if (!allowed.contains(key)) {
                throw invalid(key, "Bộ lọc không được hỗ trợ");
            }
        }
        if ("experiments".equals(definition.path())) {
            addUuid(query, values, where, "site_id", "t.site_id");
            String status = query.get("status");
            if (status != null && !status.isBlank()) {
                if (!EXPERIMENT_STATUSES.contains(status)) {
                    throw invalid("status", "Trạng thái thí nghiệm không hợp lệ");
                }
                addClause(values, where, "t.status = ?", status);
            }
            addSearch(query, values, where, "q", "t.experiment_code", "t.title");
        } else if ("treatments".equals(definition.path())) {
            addUuid(query, values, where, "experiment_id", "t.experiment_id");
            addExact(query, values, where, "experiment_code", "t.experiment_code");
            String controlFlag = query.get("control_flag");
            if (controlFlag != null && !controlFlag.isBlank()) {
                if (!"true".equalsIgnoreCase(controlFlag) && !"false".equalsIgnoreCase(controlFlag)) {
                    throw invalid("control_flag", "Phải là true hoặc false");
                }
                addClause(values, where, "t.control_flag = ?", Boolean.parseBoolean(controlFlag));
            }
        } else if ("treatment-applications".equals(definition.path())) {
            addUuid(query, values, where, "plot_id", "t.plot_id");
            addExact(query, values, where, "plot_code", "t.plot_code");
            addUuid(query, values, where, "treatment_id", "t.treatment_id");
            addUuid(query, values, where, "experiment_id", "t.experiment_id");
            String active = query.get("active");
            if (active != null && !active.isBlank()) {
                if (!"true".equalsIgnoreCase(active) && !"false".equalsIgnoreCase(active)) {
                    throw invalid("active", "Phải là true hoặc false");
                }
                String comparison = Boolean.parseBoolean(active)
                        ? "t.effective_from <= now() AND (t.effective_to IS NULL OR t.effective_to > now())"
                        : "NOT (t.effective_from <= now() AND (t.effective_to IS NULL OR t.effective_to > now()))";
                addClause(values, where, comparison);
            }
        } else if ("growth-stages".equals(definition.path())) {
            addUuid(query, values, where, "crop_id", "t.crop_id");
        } else {
            addUuid(query, values, where, "crop_season_id", "t.crop_season_id");
            addUuid(query, values, where, "plot_id", "t.plot_id");
        }
        return new FilterQuery(where.toString(), values);
    }

    private void checkRules(Definition definition, Map<String, Object> row, Map<String, Object> existing) {
        if ("experiments".equals(definition.path())) {
            LocalDate startedOn = dateValue(row.get("started_on"), "started_on");
            LocalDate endedOn = row.get("ended_on") == null ? null : dateValue(row.get("ended_on"), "ended_on");
            if (endedOn != null && endedOn.isBefore(startedOn)) {
                throw invalid("ended_on", "Ngày kết thúc không được trước ngày bắt đầu");
            }
            String status = String.valueOf(row.get("status"));
            if ("COMPLETED".equals(status) && endedOn == null) {
                throw invalid("ended_on", "Thí nghiệm hoàn thành phải có ngày kết thúc");
            }
            if (existing != null) {
                String previousStatus = String.valueOf(existing.get("status"));
                boolean validTransition = switch (previousStatus) {
                    case "PLANNED" -> Set.of("PLANNED", "RUNNING", "CANCELLED").contains(status);
                    case "RUNNING" -> Set.of("RUNNING", "COMPLETED", "CANCELLED").contains(status);
                    case "COMPLETED", "CANCELLED" -> previousStatus.equals(status);
                    default -> false;
                };
                if (!validTransition) {
                    throw AppException.conflict("Không thể chuyển trạng thái thí nghiệm từ "
                            + previousStatus + " sang " + status);
                }
            }
        } else if ("treatments".equals(definition.path())) {
            UUID biocharBatchId = (UUID) row.get("biochar_batch_id");
            UUID enrichmentBatchId = (UUID) row.get("enrichment_batch_id");
            if (biocharBatchId != null) {
                requireSafeBiocharBatch(biocharBatchId);
            }
            if (enrichmentBatchId != null) {
                List<String> statuses = jdbcTemplate.query(
                        """
                        SELECT b.safety_status
                          FROM biochar.enrichment_batches eb
                          JOIN biochar.biochar_batches b ON b.biochar_batch_id = eb.biochar_batch_id
                         WHERE eb.enrichment_batch_id = ?
                        """,
                        (rs, rowNumber) -> rs.getString(1),
                        enrichmentBatchId);
                if (statuses.isEmpty()) {
                    throw AppException.notFound("Lô làm giàu không tồn tại");
                }
                if ("FAILED".equals(statuses.getFirst())) {
                    throw AppException.conflict("Không thể sử dụng lô biochar không đạt an toàn");
                }
            }
        } else if ("treatment-applications".equals(definition.path())) {
            UUID plotId = (UUID) row.get("plot_id");
            UUID treatmentId = (UUID) row.get("treatment_id");
            List<Map<String, Object>> plots = jdbcTemplate.queryForList(
                    "SELECT site_id, status FROM farm.plots WHERE plot_id = ? FOR UPDATE", plotId);
            if (plots.isEmpty()) {
                throw AppException.notFound("Ô thí nghiệm không tồn tại");
            }
            Map<String, Object> plot = plots.getFirst();
            if (!"ACTIVE".equals(plot.get("status"))) {
                throw AppException.conflict("Chỉ có thể áp dụng nghiệm thức lên ô đang hoạt động");
            }
            List<Map<String, Object>> experiments = jdbcTemplate.queryForList(
                    """
                    SELECT e.site_id, e.status
                      FROM experiment.treatments t
                      JOIN experiment.experiments e ON e.experiment_id = t.experiment_id
                     WHERE t.treatment_id = ?
                    """,
                    treatmentId);
            if (experiments.isEmpty()) {
                throw AppException.notFound("Nghiệm thức không tồn tại");
            }
            Map<String, Object> experiment = experiments.getFirst();
            if (!plot.get("site_id").equals(experiment.get("site_id"))) {
                throw AppException.conflict("Ô phải thuộc khu thí nghiệm đã chọn");
            }
            if (!Set.of("PLANNED", "RUNNING").contains(experiment.get("status"))) {
                throw AppException.conflict("Không thể áp dụng nghiệm thức cho thí nghiệm đã kết thúc");
            }
            UUID cropSeasonId = (UUID) row.get("crop_season_id");
            if (cropSeasonId != null) {
                List<UUID> seasonPlots = jdbcTemplate.query(
                        "SELECT plot_id FROM farm.crop_seasons WHERE crop_season_id = ?",
                        (rs, rowNumber) -> rs.getObject("plot_id", UUID.class),
                        cropSeasonId);
                if (seasonPlots.isEmpty()) {
                    throw AppException.notFound("Mùa vụ không tồn tại");
                }
                if (!plotId.equals(seasonPlots.getFirst())) {
                    throw AppException.conflict("Mùa vụ được chọn không thuộc ô này");
                }
            }
            Timestamp effectiveFrom = instantValue(row.get("effective_from"), "effective_from");
            Timestamp effectiveTo = row.get("effective_to") == null
                    ? null
                    : instantValue(row.get("effective_to"), "effective_to");
            List<Map<String, Object>> overlaps = jdbcTemplate.queryForList(
                    """
                    SELECT application_id
                      FROM experiment.treatment_applications
                     WHERE plot_id = ?
                       AND application_id IS DISTINCT FROM ?
                       AND effective_from < COALESCE(?::timestamptz, 'infinity'::timestamptz)
                       AND COALESCE(effective_to, 'infinity'::timestamptz) > ?::timestamptz
                    """,
                    plotId,
                    existing == null ? null : existing.get("application_id"),
                    effectiveTo,
                    effectiveFrom);
            if (!overlaps.isEmpty()) {
                throw AppException.conflict("Ô này đã có một nghiệm thức hiệu lực trong khoảng thời gian đã chọn");
            }
        } else if ("plot-growth-stages".equals(definition.path())) {
            UUID cropSeasonId = (UUID) row.get("crop_season_id");
            UUID growthStageId = (UUID) row.get("growth_stage_id");
            List<Map<String, Object>> relationships = jdbcTemplate.queryForList(
                    """
                    SELECT cs.crop_id AS season_crop_id, gs.crop_id AS stage_crop_id
                      FROM farm.crop_seasons cs
                      JOIN experiment.growth_stages gs ON gs.growth_stage_id = ?
                     WHERE cs.crop_season_id = ?
                    """,
                    growthStageId,
                    cropSeasonId);
            if (relationships.isEmpty()) {
                throw AppException.notFound("Mùa vụ hoặc giai đoạn sinh trưởng không tồn tại");
            }
            Map<String, Object> relationship = relationships.getFirst();
            if (!relationship.get("season_crop_id").equals(relationship.get("stage_crop_id"))) {
                throw AppException.conflict("Giai đoạn sinh trưởng không thuộc loại cây của mùa vụ");
            }
        }
    }

    private void requireSafeBiocharBatch(UUID batchId) {
        List<String> statuses = jdbcTemplate.query(
                "SELECT safety_status FROM biochar.biochar_batches WHERE biochar_batch_id = ?",
                (rs, rowNumber) -> rs.getString(1),
                batchId);
        if (statuses.isEmpty()) {
            throw AppException.notFound("Lô biochar không tồn tại");
        }
        if ("FAILED".equals(statuses.getFirst())) {
            throw AppException.conflict("Không thể sử dụng lô biochar không đạt an toàn");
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
                case INSTANT -> Timestamp.from(OffsetDateTime.parse(String.valueOf(value)).toInstant());
                case DECIMAL -> new BigDecimal(String.valueOf(value));
                case INTEGER -> new BigDecimal(String.valueOf(value)).intValueExact();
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

    private void validate(Definition definition, Map<String, Object> row) {
        for (String field : definition.requiredFields()) {
            if (row.get(field) == null) {
                throw invalid(field, "Trường bắt buộc");
            }
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String field = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String text) {
                if (text.isBlank() && definition.requiredFields().contains(field)) {
                    throw invalid(field, "Không được để trống");
                }
                int maxLength = field.endsWith("_code") ? 32
                        : "title".equals(field) || "name".equals(field) ? 255
                        : "design_type".equals(field) ? 32
                        : "name_vi".equals(field) ? 128
                        : "microbial_formula".equals(field) || "fertilizer_desc".equals(field) ? 255
                        : Integer.MAX_VALUE;
                if (text.length() > maxLength) {
                    throw invalid(field, "Tối đa " + maxLength + " ký tự");
                }
            }
        }
        if ("experiments".equals(definition.path())) {
            String status = String.valueOf(row.get("status"));
            if (!EXPERIMENT_STATUSES.contains(status)) {
                throw invalid("status", "Trạng thái thí nghiệm không hợp lệ");
            }
            String designType = String.valueOf(row.get("design_type"));
            if (!DESIGN_TYPES.contains(designType)) {
                throw invalid("design_type", "Kiểu thiết kế thí nghiệm không hợp lệ");
            }
            if ((Integer) row.get("replicates") < 1) {
                throw invalid("replicates", "Số lần lặp phải lớn hơn 0");
            }
        } else if ("treatments".equals(definition.path())) {
            BigDecimal dose = (BigDecimal) row.get("biochar_dose_kg_m2");
            if (dose.signum() < 0) {
                throw invalid("biochar_dose_kg_m2", "Liều biochar không được âm");
            }
            boolean control = Boolean.TRUE.equals(row.get("control_flag"));
            UUID biocharBatchId = (UUID) row.get("biochar_batch_id");
            UUID enrichmentBatchId = (UUID) row.get("enrichment_batch_id");
            if (control && (dose.signum() != 0 || biocharBatchId != null || enrichmentBatchId != null)) {
                throw invalid("control_flag", "Nghiệm thức đối chứng phải có liều 0 và không gắn lô biochar");
            }
            if (!control && dose.signum() > 0
                    && (biocharBatchId == null) == (enrichmentBatchId == null)) {
                throw invalid("biochar_batch_id", "Nghiệm thức có biochar phải gắn đúng một lô biochar hoặc lô làm giàu");
            }
        } else if ("treatment-applications".equals(definition.path())) {
            int replicateNo = (Integer) row.get("replicate_no");
            if (replicateNo < 1 || replicateNo > Short.MAX_VALUE) {
                throw invalid("replicate_no", "Số lần lặp phải từ 1 đến 32767");
            }
            Timestamp effectiveFrom = instantValue(row.get("effective_from"), "effective_from");
            if (row.get("effective_to") != null
                    && !instantValue(row.get("effective_to"), "effective_to").after(effectiveFrom)) {
                throw invalid("effective_to", "Thời điểm kết thúc phải sau thời điểm bắt đầu");
            }
            if (row.get("actual_dose_kg_m2") instanceof BigDecimal dose && dose.signum() < 0) {
                throw invalid("actual_dose_kg_m2", "Liều thực tế không được âm");
            }
        } else if ("growth-stages".equals(definition.path())) {
            int stageOrder = (Integer) row.get("stage_order");
            if (stageOrder < 1 || stageOrder > Short.MAX_VALUE) {
                throw invalid("stage_order", "Thứ tự giai đoạn phải từ 1 đến 32767");
            }
            Object typicalDays = row.get("typical_days_from_planting");
            if (typicalDays instanceof Integer days && days < 0) {
                throw invalid("typical_days_from_planting", "Số ngày điển hình không được âm");
            }
        } else {
            Timestamp startedAt = instantValue(row.get("started_at"), "started_at");
            if (row.get("ended_at") != null
                    && !instantValue(row.get("ended_at"), "ended_at").after(startedAt)) {
                throw invalid("ended_at", "Thời điểm kết thúc phải sau thời điểm bắt đầu");
            }
        }
    }

    private String placeholders(List<String> columns) {
        return String.join(", ", columns.stream().map(field -> "?").toList());
    }

    private String assignments(List<String> columns) {
        return String.join(", ", columns.stream().map(field -> field + " = ?").toList());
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

    private Timestamp instantValue(Object value, String field) {
        if (value instanceof Timestamp timestamp) {
            return timestamp;
        }
        try {
            return Timestamp.from(OffsetDateTime.parse(String.valueOf(value)).toInstant());
        } catch (DateTimeParseException exception) {
            throw invalid(field, "Thời điểm phải có định dạng ISO-8601 kèm múi giờ");
        }
    }

    private Timestamp defaultEffectiveFrom(Object appliedOn) {
        if (appliedOn == null) {
            throw invalid("applied_on", "Trường bắt buộc");
        }
        LocalDate date = appliedOn instanceof LocalDate localDate
                ? localDate
                : dateValue(appliedOn, "applied_on");
        return Timestamp.from(date.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
    }

    private AppException invalid(String field, String message) {
        return new AppException(400, "VALIDATION_ERROR", message, List.of(new ErrorDetail(field, message)));
    }
}
