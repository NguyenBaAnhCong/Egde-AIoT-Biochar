package vn.aiot.biochar.dao.impl;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.dao.IPaginationSortingDao;

/**
 * Phần cài đặt JDBC dùng chung cho các DAO TV6: getById, getAll (phân trang + sắp xếp theo cột
 * được phép), count, search và các hàm đọc cột an toàn với giá trị NULL.
 */
public abstract class AbstractJdbcDao<Pk, E> implements IPaginationSortingDao<Pk, E> {

    private static final int MAX_PAGE_SIZE = 1000;

    protected final JdbcTemplate jdbcTemplate;
    protected final JsonMapper jsonMapper;

    protected AbstractJdbcDao(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    /** Câu SELECT ... FROM ... (không có WHERE/ORDER BY). */
    protected abstract String selectSql();

    /** Biểu thức khoá chính trong {@link #selectSql()}, ví dụ {@code m.model_id}. */
    protected abstract String idColumn();

    /** Tên trường được phép sắp xếp → biểu thức SQL tương ứng. */
    protected abstract Map<String, String> sortColumns();

    /** Thứ tự mặc định, ví dụ {@code m.created_at DESC}. */
    protected abstract String defaultOrder();

    /** Các cột văn bản dùng cho tìm kiếm ILIKE. */
    protected abstract List<String> searchColumns();

    protected abstract RowMapper<E> rowMapper();

    @Override
    public E getById(Pk id) {
        List<E> rows = jdbcTemplate.query(selectSql() + " WHERE " + idColumn() + " = ?", rowMapper(), id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public List<E> getAll() {
        return getAll(null, null, null, null);
    }

    @Override
    public List<E> getAll(String orderBy, String orderType) {
        return getAll(null, null, orderBy, orderType);
    }

    @Override
    public List<E> getAll(Integer offset, Integer limit) {
        return getAll(offset, limit, null, null);
    }

    @Override
    public List<E> getAll(Integer offset, Integer limit, String orderBy, String orderType) {
        List<Object> arguments = new ArrayList<>();
        String sql = selectSql() + orderBy(orderBy, orderType) + page(offset, limit, arguments);
        return jdbcTemplate.query(sql, rowMapper(), arguments.toArray());
    }

    @Override
    public long count() {
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM (" + selectSql() + ") counted", Long.class);
        return total == null ? 0 : total;
    }

    @Override
    public List<E> search(String queryStr, Integer limit, Integer offset, String orderBy, String orderType) {
        List<Object> arguments = new ArrayList<>();
        String sql = selectSql() + searchWhere(queryStr, arguments) + orderBy(orderBy, orderType)
                + page(offset, limit, arguments);
        return jdbcTemplate.query(sql, rowMapper(), arguments.toArray());
    }

    @Override
    public long countSearch(String queryStr) {
        List<Object> arguments = new ArrayList<>();
        String sql = "SELECT count(*) FROM (" + selectSql() + searchWhere(queryStr, arguments) + ") counted";
        Long total = jdbcTemplate.queryForObject(sql, Long.class, arguments.toArray());
        return total == null ? 0 : total;
    }

    protected String orderBy(String orderBy, String orderType) {
        String expression = orderBy == null ? null : sortColumns().get(orderBy);
        if (expression == null) {
            return " ORDER BY " + defaultOrder();
        }
        String direction = "asc".equalsIgnoreCase(orderType) ? "ASC" : "DESC";
        return " ORDER BY " + expression + " " + direction + ", " + idColumn();
    }

    private String page(Integer offset, Integer limit, List<Object> arguments) {
        if (limit == null) {
            return "";
        }
        arguments.add(Math.max(1, Math.min(MAX_PAGE_SIZE, limit)));
        arguments.add(offset == null ? 0 : Math.max(0, offset));
        return " LIMIT ? OFFSET ?";
    }

    private String searchWhere(String queryStr, List<Object> arguments) {
        if (queryStr == null || queryStr.isBlank() || searchColumns().isEmpty()) {
            return "";
        }
        String pattern = "%" + queryStr.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        List<String> conditions = new ArrayList<>();
        for (String column : searchColumns()) {
            conditions.add(column + " ILIKE ?");
            arguments.add(pattern);
        }
        return " WHERE (" + String.join(" OR ", conditions) + ")";
    }

    protected static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }

    protected static Long longValue(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Long.class);
    }

    protected static Integer intValue(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Integer.class);
    }

    protected static Boolean bool(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Boolean.class);
    }

    protected static OffsetDateTime time(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }

    protected static List<String> strings(ResultSet rs, String column) throws SQLException {
        Array array = rs.getArray(column);
        if (array == null) {
            return null;
        }
        try {
            Object[] values = (Object[]) array.getArray();
            return Arrays.stream(values).map(value -> value == null ? null : value.toString()).toList();
        } finally {
            array.free();
        }
    }

    protected Object readJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return jsonMapper.readValue(value, Object.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Không thể đọc dữ liệu JSON TV6 từ database.", exception);
        }
    }

    protected String writeJson(Object value) {
        if (value == null) {
            return "null";
        }
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Không thể chuyển dữ liệu TV6 thành JSON.", exception);
        }
    }
}
