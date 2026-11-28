package vn.aiot.biochar.modules.users;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.RoleDao;
import vn.aiot.biochar.dto.OrganizationRecord;
import vn.aiot.biochar.dto.OrganizationView;
import vn.aiot.biochar.dto.PermissionRecord;
import vn.aiot.biochar.dto.PermissionView;
import vn.aiot.biochar.dto.RoleDetail;
import vn.aiot.biochar.dto.RoleRecord;
import vn.aiot.biochar.dto.RoleSummary;
import vn.aiot.biochar.modules.auth.UserContextService;

@Service
public class RolesAdminService {

    private static final List<String> ADMIN_REQUIRED_PERMISSIONS =
            List.of("iam.admin", "iam.read", "iam.write");
    private static final List<String> ORGANIZATION_TYPES =
            List.of("RESEARCH", "UNIVERSITY", "FARM", "COMPANY", "GOVERNMENT");

    private final RoleDao roleDao;
    private final UserTransactionService transactions;
    private final UserContextService userContextService;

    public RolesAdminService(
            RoleDao roleDao,
            UserTransactionService transactions,
            UserContextService userContextService) {
        this.roleDao = roleDao;
        this.transactions = transactions;
        this.userContextService = userContextService;
    }

    public List<RoleSummary> listRoles() {
        return roleDao.findRoles();
    }

    public RoleDetail getRole(UUID id) {
        RoleRecord role = roleDao.findRole(id);
        if (role == null) {
            throw AppException.notFound("Không tìm thấy vai trò");
        }
        List<PermissionView> permissions = roleDao.findRolePermissions(id);
        return new RoleDetail(role.id(), role.roleCode(), role.name(), role.description(), permissions);
    }

    public List<PermissionView> listPermissions() {
        return roleDao.findPermissions();
    }

    public RoleDetail setRolePermissions(UUID actorId, UUID roleId, List<String> permissionCodes) {
        transactions.execute(actorId, "Cập nhật quyền của vai trò", () -> {
            List<String> roles = roleDao.lockRolesAndFindRoleCode(roleId);
            if (roles.isEmpty()) {
                throw AppException.notFound("Không tìm thấy vai trò");
            }

            List<String> uniqueCodes = permissionCodes.stream().distinct().toList();
            if ("ADMIN".equals(roles.getFirst())) {
                List<String> missingRequired = ADMIN_REQUIRED_PERMISSIONS.stream()
                        .filter(code -> !uniqueCodes.contains(code)).toList();
                if (!missingRequired.isEmpty()) {
                    throw new AppException(400, "PROTECTED_ROLE",
                            "Vai trò ADMIN phải giữ các quyền: " + String.join(", ", missingRequired));
                }
            }

            List<PermissionRecord> found = roleDao.findPermissionsByCode(uniqueCodes);
            List<String> missing = uniqueCodes.stream()
                    .filter(code -> found.stream().noneMatch(permission -> permission.code().equals(code))).toList();
            if (!missing.isEmpty()) {
                throw new AppException(400, "VALIDATION_ERROR", "Quyền không tồn tại",
                        List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail(
                                "permission_codes", "Không có: " + String.join(", ", missing))));
            }

            roleDao.replacePermissions(roleId, found);
            if (roleDao.countAdminPermission(actorId) == 0) {
                throw new AppException(400, "SELF_LOCKOUT",
                        "Thay đổi này sẽ làm bạn mất quyền iam.admin của chính mình");
            }
            return null;
        });
        userContextService.invalidate(null);
        return getRole(roleId);
    }

    public List<OrganizationView> listOrganizations() {
        return roleDao.findOrganizations();
    }

    public OrganizationView createOrganization(UUID actorId, String code, String name, String orgType) {
        try {
            OrganizationRecord created = transactions.execute(
                    actorId, "Tạo tổ chức", () -> roleDao.insertOrganization(code, name, orgType));
            return new OrganizationView(
                    created.id(), created.code(), created.name(), created.orgType(), created.createdAt(), 0);
        } catch (DuplicateKeyException exception) {
            throw new AppException(409, "CONFLICT", "Mã tổ chức đã tồn tại",
                    List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail("code", "Đã tồn tại")));
        }
    }

    public OrganizationView updateOrganization(
            UUID actorId, UUID id, String name, String orgType) {
        if (name == null && orgType == null) {
            throw AppException.badRequest("Không có trường nào để cập nhật");
        }
        OrganizationRecord updated = transactions.execute(
                actorId, "Cập nhật tổ chức", () -> roleDao.updateOrganization(id, name, orgType));
        if (updated == null) {
            throw AppException.notFound("Không tìm thấy tổ chức");
        }
        int userCount = roleDao.countUsersInOrganization(id);
        return new OrganizationView(
                updated.id(), updated.code(), updated.name(), updated.orgType(), updated.createdAt(),
                userCount);
    }

    public void validateOrganizationType(String orgType) {
        if (!ORGANIZATION_TYPES.contains(orgType)) {
            throw AppException.badRequest("org_type không hợp lệ");
        }
    }
}
