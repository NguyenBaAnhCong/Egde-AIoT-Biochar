package vn.aiot.biochar.dao;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dto.OrganizationRecord;
import vn.aiot.biochar.dto.OrganizationView;
import vn.aiot.biochar.dto.PermissionRecord;
import vn.aiot.biochar.dto.PermissionView;
import vn.aiot.biochar.dto.RoleRecord;
import vn.aiot.biochar.dto.RoleSummary;

@Repository
public class JdbcRoleDao implements RoleDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcRoleDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<RoleSummary> findRoles() {
        return jdbcTemplate.query("""
                SELECT r.role_id, r.role_code, r.name, r.description,
                       (SELECT count(*)::int FROM iam.role_permissions rp WHERE rp.role_id = r.role_id) AS permission_count,
                       (SELECT count(*)::int FROM iam.user_roles ur
                          JOIN iam.users u ON u.user_id = ur.user_id
                         WHERE ur.role_id = r.role_id AND u.is_active) AS active_user_count
                  FROM iam.roles r
                 ORDER BY r.role_code
                """, (rs, row) -> new RoleSummary(
                rs.getObject("role_id", UUID.class),
                rs.getString("role_code"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getInt("permission_count"),
                rs.getInt("active_user_count")));
    }

    @Override
    public RoleRecord findRole(UUID id) {
        List<RoleRecord> rows = jdbcTemplate.query(
                "SELECT role_id, role_code, name, description FROM iam.roles WHERE role_id = ?",
                (rs, row) -> new RoleRecord(
                        rs.getObject("role_id", UUID.class),
                        rs.getString("role_code"),
                        rs.getString("name"),
                        rs.getString("description")), id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public List<PermissionView> findRolePermissions(UUID id) {
        return jdbcTemplate.query("""
                SELECT p.permission_code, p.domain, p.action, p.description
                  FROM iam.role_permissions rp
                  JOIN iam.permissions p ON p.permission_id = rp.permission_id
                 WHERE rp.role_id = ?
                 ORDER BY p.domain, p.permission_code
                """, (rs, row) -> new PermissionView(
                rs.getString("permission_code"),
                rs.getString("domain"),
                rs.getString("action"),
                rs.getString("description")), id);
    }

    @Override
    public List<PermissionView> findPermissions() {
        return jdbcTemplate.query("""
                SELECT permission_code, domain, action, description
                  FROM iam.permissions
                 ORDER BY domain, permission_code
                """, (rs, row) -> new PermissionView(
                rs.getString("permission_code"),
                rs.getString("domain"),
                rs.getString("action"),
                rs.getString("description")));
    }

    @Override
    public List<String> lockRolesAndFindRoleCode(UUID roleId) {
        jdbcTemplate.query(
                "SELECT role_id FROM iam.roles ORDER BY role_id FOR UPDATE",
                (rs, row) -> rs.getObject(1, UUID.class));
        return jdbcTemplate.query(
                "SELECT role_code FROM iam.roles WHERE role_id = ? FOR UPDATE",
                (rs, row) -> rs.getString(1), roleId);
    }

    @Override
    public List<PermissionRecord> findPermissionsByCode(List<String> codes) {
        List<PermissionRecord> found = new ArrayList<>();
        for (String code : codes) {
            found.addAll(jdbcTemplate.query(
                    "SELECT permission_id, permission_code FROM iam.permissions WHERE permission_code = ?",
                    (rs, row) -> new PermissionRecord(
                            rs.getObject("permission_id", UUID.class), rs.getString("permission_code")), code));
        }
        return found;
    }

    @Override
    public void replacePermissions(UUID roleId, List<PermissionRecord> permissions) {
        jdbcTemplate.update("DELETE FROM iam.role_permissions WHERE role_id = ?", roleId);
        for (PermissionRecord permission : permissions) {
            jdbcTemplate.update("""
                    INSERT INTO iam.role_permissions (role_id, permission_id)
                    VALUES (?, ?)
                    """, roleId, permission.id());
        }
    }

    @Override
    public int countAdminPermission(UUID userId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM iam.user_roles ur
                  JOIN iam.role_permissions rp ON rp.role_id = ur.role_id
                  JOIN iam.permissions p ON p.permission_id = rp.permission_id
                 WHERE ur.user_id = ? AND p.permission_code = 'iam.admin'
                """, Integer.class, userId);
        return count == null ? 0 : count;
    }

    @Override
    public List<OrganizationView> findOrganizations() {
        return jdbcTemplate.query("""
                SELECT o.organization_id, o.code, o.name, o.org_type, o.created_at,
                       (SELECT count(*)::int FROM iam.users u WHERE u.organization_id = o.organization_id) AS user_count
                  FROM iam.organizations o
                 ORDER BY o.name
                """, (rs, row) -> new OrganizationView(
                rs.getObject("organization_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("org_type"),
                rs.getTimestamp("created_at"),
                rs.getInt("user_count")));
    }

    @Override
    public OrganizationRecord insertOrganization(String code, String name, String orgType) {
        return jdbcTemplate.query("""
                INSERT INTO iam.organizations (code, name, org_type)
                VALUES (?, ?, ?)
                RETURNING organization_id, code, name, org_type, created_at
                """, (rs, row) -> new OrganizationRecord(
                rs.getObject("organization_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("org_type"),
                rs.getTimestamp("created_at")), code, name, orgType).getFirst();
    }

    @Override
    public OrganizationRecord updateOrganization(UUID id, String name, String orgType) {
        List<OrganizationRecord> rows = jdbcTemplate.query("""
                UPDATE iam.organizations
                   SET name = COALESCE(?, name), org_type = COALESCE(?, org_type)
                 WHERE organization_id = ?
                RETURNING organization_id, code, name, org_type, created_at
                """, (rs, row) -> new OrganizationRecord(
                rs.getObject("organization_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("org_type"),
                rs.getTimestamp("created_at")), name, orgType, id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public int countUsersInOrganization(UUID id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM iam.users WHERE organization_id = ?", Integer.class, id);
        return count == null ? 0 : count;
    }
}
