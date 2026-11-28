package vn.aiot.biochar.dao;

import java.sql.Array;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.modules.auth.AppUser;

@Repository
public class JdbcUserContextDao implements UserContextDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcUserContextDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public AppUser findById(UUID userId) {
        List<AppUser> users = jdbcTemplate.query("""
                SELECT u.user_id, u.username, u.email, u.full_name, u.is_active, u.organization_id,
                       COALESCE(array_agg(DISTINCT r.role_code)
                           FILTER (WHERE r.role_code IS NOT NULL), ARRAY[]::text[]) AS roles,
                       COALESCE(array_agg(DISTINCT p.permission_code)
                           FILTER (WHERE p.permission_code IS NOT NULL), ARRAY[]::text[]) AS permissions
                  FROM iam.users u
                  LEFT JOIN iam.user_roles ur ON ur.user_id = u.user_id
                  LEFT JOIN iam.roles r ON r.role_id = ur.role_id
                  LEFT JOIN iam.role_permissions rp ON rp.role_id = r.role_id
                  LEFT JOIN iam.permissions p ON p.permission_id = rp.permission_id
                 WHERE u.user_id = ?
                 GROUP BY u.user_id
                """, (rs, row) -> new AppUser(
                rs.getObject("user_id", UUID.class),
                rs.getString("username"),
                rs.getString("email"),
                rs.getString("full_name"),
                rs.getBoolean("is_active"),
                rs.getObject("organization_id", UUID.class),
                strings(rs.getArray("roles")),
                strings(rs.getArray("permissions"))), userId);
        return users.isEmpty() ? null : users.getFirst();
    }

    private List<String> strings(Array sqlArray) throws SQLException {
        if (sqlArray == null) {
            return List.of();
        }
        Object[] values = (Object[]) sqlArray.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }
}
