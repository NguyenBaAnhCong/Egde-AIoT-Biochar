package vn.aiot.biochar.dao;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.dto.OrganizationRecord;
import vn.aiot.biochar.dto.OrganizationView;
import vn.aiot.biochar.dto.PermissionRecord;
import vn.aiot.biochar.dto.PermissionView;
import vn.aiot.biochar.dto.RoleRecord;
import vn.aiot.biochar.dto.RoleSummary;

public interface RoleDao {

    List<RoleSummary> findRoles();

    RoleRecord findRole(UUID id);

    List<PermissionView> findRolePermissions(UUID id);

    List<PermissionView> findPermissions();

    List<String> lockRolesAndFindRoleCode(UUID roleId);

    List<PermissionRecord> findPermissionsByCode(List<String> codes);

    void replacePermissions(UUID roleId, List<PermissionRecord> permissions);

    int countAdminPermission(UUID userId);

    List<OrganizationView> findOrganizations();

    OrganizationRecord insertOrganization(String code, String name, String orgType);

    OrganizationRecord updateOrganization(UUID id, String name, String orgType);

    int countUsersInOrganization(UUID id);
}
