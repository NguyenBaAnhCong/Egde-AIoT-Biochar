package vn.aiot.biochar.dao;

import java.sql.Array;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dto.UserPage;
import vn.aiot.biochar.dto.UserRoleRecord;
import vn.aiot.biochar.dto.UserView;

@Repository
public class JdbcUserDao implements UserDao {

    private static final String USER_SELECT = """
            SELECT u.user_id, u.username, u.email, u.full_name, u.is_active, u.organization_id,
                   o.name AS organization_name, u.created_at,
                   COALESCE(array_agg(DISTINCT r.role_code)
                       FILTER (WHERE r.role_code IS NOT NULL), ARRAY[]::text[]) AS roles,
                   (SELECT max(a.occurred_at) FROM audit.access_logs a
                     WHERE a.user_id = u.user_id AND a.action = 'LOGIN') AS last_login_at
              FROM iam.users u
              LEFT JOIN iam.organizations o ON o.organization_id = u.organization_id
              LEFT JOIN iam.user_roles ur ON ur.user_id = u.user_id
              LEFT JOIN iam.roles r ON r.role_id = ur.role_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcUserDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public UserPage findPage(
            String query, Boolean active, String role, int page, int limit) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            where.append("""
                     AND (u.username ILIKE ? ESCAPE '\\'
                          OR u.email ILIKE ? ESCAPE '\\'
                          OR u.full_name ILIKE ? ESCAPE '\\')
                    """);
            String pattern = "%" + escapeLike(query.trim()) + "%";
            parameters.addAll(List.of(pattern, pattern, pattern));
        }
        if (active != null) {
            where.append(" AND u.is_active = ?");
            parameters.add(active);
        }
        if (role != null && !role.isBlank()) {
            where.append("""
                     AND EXISTS (SELECT 1 FROM iam.user_roles x
                                  JOIN iam.roles y ON y.role_id = x.role_id
                                 WHERE x.user_id = u.user_id AND y.role_code = ?)
                    """);
            parameters.add(role);
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM iam.users u" + where, Long.class, parameters.toArray());
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(limit);
        pageParameters.add((page - 1) * limit);
        List<UserView> rows = jdbcTemplate.query(
                USER_SELECT + where
                        + " GROUP BY u.user_id, o.name ORDER BY u.created_at DESC, u.username LIMIT ? OFFSET ?",
                (rs, row) -> mapUser(rs, false), pageParameters.toArray());
        return new UserPage(rows, page, limit, total == null ? 0 : total);
    }

    @Override
    public UserView findById(UUID id) {
        List<UserView> users = jdbcTemplate.query(
                USER_SELECT + " WHERE u.user_id = ? GROUP BY u.user_id, o.name",
                (rs, row) -> mapUser(rs, true), id);
        return users.isEmpty() ? null : users.getFirst();
    }

    @Override
    public UUID insert(
            String username, String email, String fullName, String passwordHash, UUID organizationId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO iam.users (username, email, full_name, password_hash, organization_id)
                VALUES (?, ?, ?, ?, ?)
                RETURNING user_id
                """, UUID.class, username, email, fullName, passwordHash, organizationId);
    }

    @Override
    public void updateProfile(
            UUID id, String fullName, String email, boolean organizationIdPresent, UUID organizationId) {
        List<String> assignments = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        if (fullName != null) {
            assignments.add("full_name = ?");
            values.add(fullName);
        }
        if (email != null) {
            assignments.add("email = ?");
            values.add(email);
        }
        if (organizationIdPresent) {
            assignments.add("organization_id = ?");
            values.add(organizationId);
        }
        if (!assignments.isEmpty()) {
            values.add(id);
            jdbcTemplate.update("UPDATE iam.users SET " + String.join(", ", assignments)
                    + " WHERE user_id = ?", values.toArray());
        }
    }

    @Override
    public void setActive(UUID id, boolean active) {
        jdbcTemplate.update("UPDATE iam.users SET is_active = ? WHERE user_id = ?", active, id);
    }

    @Override
    public int updatePassword(UUID id, String passwordHash) {
        return jdbcTemplate.update(
                "UPDATE iam.users SET password_hash = ? WHERE user_id = ?", passwordHash, id);
    }

    @Override
    public List<String> permissions(UUID userId) {
        return jdbcTemplate.query("""
                SELECT DISTINCT p.permission_code
                  FROM iam.user_roles ur
                  JOIN iam.role_permissions rp ON rp.role_id = ur.role_id
                  JOIN iam.permissions p ON p.permission_id = rp.permission_id
                 WHERE ur.user_id = ?
                 ORDER BY p.permission_code
                """, (rs, row) -> rs.getString(1), userId);
    }

    @Override
    public List<UserRoleRecord> findRolesByCodes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        return jdbcTemplate.execute(
                (org.springframework.jdbc.core.ConnectionCallback<List<UserRoleRecord>>) connection -> {
                    try (var statement = connection.prepareStatement(
                            "SELECT role_id, role_code FROM iam.roles WHERE role_code = ANY (?)")) {
                        statement.setArray(1, connection.createArrayOf("text", codes.toArray()));
                        try (var result = statement.executeQuery()) {
                            List<UserRoleRecord> found = new ArrayList<>();
                            while (result.next()) {
                                found.add(new UserRoleRecord(
                                        result.getObject("role_id", UUID.class), result.getString("role_code")));
                            }
                            return found;
                        }
                    }
                });
    }

    @Override
    public void replaceRoles(UUID userId, List<UUID> roleIds, UUID grantedBy) {
        jdbcTemplate.update("DELETE FROM iam.user_roles WHERE user_id = ?", userId);
        for (UUID roleId : roleIds) {
            jdbcTemplate.update("""
                    INSERT INTO iam.user_roles (user_id, role_id, granted_by)
                    VALUES (?, ?, ?)
                    """, userId, roleId, grantedBy);
        }
    }

    @Override
    public boolean lockUserAndAdminRole(UUID id) {
        List<UUID> users = jdbcTemplate.query(
                "SELECT user_id FROM iam.users WHERE user_id = ? FOR UPDATE",
                (rs, row) -> rs.getObject(1, UUID.class), id);
        if (users.isEmpty()) {
            return false;
        }
        jdbcTemplate.query(
                "SELECT role_id FROM iam.roles WHERE role_code = 'ADMIN' FOR UPDATE",
                (rs, row) -> rs.getObject(1, UUID.class));
        return true;
    }

    @Override
    public boolean hasAdminRole(UUID userId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM iam.user_roles ur
                  JOIN iam.roles r ON r.role_id = ur.role_id
                 WHERE ur.user_id = ? AND r.role_code = 'ADMIN'
                """, Integer.class, userId);
        return count != null && count > 0;
    }

    @Override
    public int countOtherActiveAdmins(UUID excludedId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(DISTINCT u.user_id)::int
                  FROM iam.users u
                  JOIN iam.user_roles ur ON ur.user_id = u.user_id
                  JOIN iam.roles r ON r.role_id = ur.role_id
                 WHERE r.role_code = 'ADMIN' AND u.is_active AND u.user_id <> ?
                """, Integer.class, excludedId);
        return count == null ? 0 : count;
    }

    private UserView mapUser(java.sql.ResultSet rs, boolean includePermissions)
            throws SQLException {
        List<String> roles = strings(rs.getArray("roles"));
        List<String> permissions = includePermissions
                ? permissions(rs.getObject("user_id", UUID.class))
                : List.of();
        return new UserView(
                rs.getObject("user_id", UUID.class),
                rs.getString("username"),
                rs.getString("email"),
                rs.getString("full_name"),
                rs.getBoolean("is_active"),
                rs.getObject("organization_id", UUID.class),
                rs.getString("organization_name"),
                rs.getTimestamp("created_at"),
                roles,
                rs.getTimestamp("last_login_at"),
                permissions);
    }

    private List<String> strings(Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        Object[] values = (Object[]) array.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
