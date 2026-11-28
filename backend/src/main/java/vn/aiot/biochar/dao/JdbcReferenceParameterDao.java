package vn.aiot.biochar.dao;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dto.ReferenceParameterView;

@Repository
public class JdbcReferenceParameterDao implements ReferenceParameterDao {

    private static final String COLUMNS =
            "parameter_code, name_vi, unit, category, physical_min, physical_max, description";

    private final JdbcTemplate jdbcTemplate;

    public JdbcReferenceParameterDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<ReferenceParameterView> findAll(String category) {
        String sql = "SELECT " + COLUMNS + " FROM ref.parameters"
                + (category == null ? "" : " WHERE category = ?")
                + " ORDER BY category, parameter_code";
        return category == null
                ? jdbcTemplate.query(sql, this::mapParameter)
                : jdbcTemplate.query(sql, this::mapParameter, category);
    }

    @Override
    public ReferenceParameterView findByCode(String code) {
        List<ReferenceParameterView> rows = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM ref.parameters WHERE parameter_code = ?",
                this::mapParameter, code);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public ReferenceParameterView findByCodeForUpdate(String code) {
        List<ReferenceParameterView> rows = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM ref.parameters WHERE parameter_code = ? FOR UPDATE",
                this::mapParameter, code);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public ReferenceParameterView insert(
            String code, String name, String unit, String category,
            java.math.BigDecimal physicalMin, java.math.BigDecimal physicalMax, String description) {
        return jdbcTemplate.query("""
                INSERT INTO ref.parameters
                    (parameter_code, name_vi, unit, category, physical_min, physical_max, description)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING parameter_code, name_vi, unit, category, physical_min, physical_max, description
                """, this::mapParameter, code, name, unit, category,
                physicalMin, physicalMax, description).getFirst();
    }

    @Override
    public ReferenceParameterView update(String code, Map<String, Object> values) {
        List<String> assignments = new ArrayList<>();
        List<Object> parameters = new ArrayList<>();
        values.forEach((column, value) -> {
            assignments.add(column + " = ?");
            parameters.add(value);
        });
        parameters.add(code);
        return jdbcTemplate.query("""
                UPDATE ref.parameters SET
                """ + String.join(", ", assignments) + " WHERE parameter_code = ? RETURNING " + COLUMNS,
                this::mapParameter, parameters.toArray()).getFirst();
    }

    private ReferenceParameterView mapParameter(
            java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new ReferenceParameterView(
                rs.getString("parameter_code"),
                rs.getString("name_vi"),
                rs.getString("unit"),
                rs.getString("category"),
                rs.getBigDecimal("physical_min"),
                rs.getBigDecimal("physical_max"),
                rs.getString("description"));
    }
}
