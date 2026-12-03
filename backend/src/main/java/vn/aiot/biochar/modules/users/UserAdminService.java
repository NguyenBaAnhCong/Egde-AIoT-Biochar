package vn.aiot.biochar.modules.users;

import java.sql.SQLException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.UserDao;
import vn.aiot.biochar.dto.ResetPasswordResult;
import vn.aiot.biochar.dto.UserPage;
import vn.aiot.biochar.dto.UserRoleRecord;
import vn.aiot.biochar.dto.UserView;
import vn.aiot.biochar.modules.auth.UserContextService;

@Service
public class UserAdminService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDao userDao;
    private final UserTransactionService transactions;
    private final PasswordEncoder passwordEncoder;
    private final UserContextService userContextService;

    public UserAdminService(
            UserDao userDao,
            UserTransactionService transactions,
            PasswordEncoder passwordEncoder,
            UserContextService userContextService) {
        this.userDao = userDao;
        this.transactions = transactions;
        this.passwordEncoder = passwordEncoder;
        this.userContextService = userContextService;
    }

    public UserPage list(String query, Boolean active, String role, int page, int limit) {
        return userDao.findPage(query, active, role, page, limit);
    }

    public UserView get(UUID id) {
        UserView user = userDao.findById(id);
        if (user == null) {
            throw AppException.notFound("Không tìm thấy người dùng");
        }
        return user;
    }

    public UserView create(
            UUID actorId, String username, String email, String fullName, String password,
            List<String> roleCodes, UUID organizationId) {
        UUID userId;
        try {
            userId = transactions.execute(actorId, "Tạo người dùng", () -> {
                List<UUID> roleIds = roleIdsByCodes(roleCodes);
                UUID createdId = userDao.insert(
                        username, email, fullName, passwordEncoder.encode(password), organizationId);
                setRoles(createdId, roleIds, actorId);
                return createdId;
            });
        } catch (DuplicateKeyException exception) {
            throw uniqueConflict(exception);
        }
        return get(userId);
    }

    public UserView update(UUID actorId, UUID id, UpdateUserRequest request) {
        try {
            transactions.execute(actorId, "Cập nhật người dùng", () -> {
                lockUser(id);
                if (request.roleCodes() != null) {
                    if (actorId.equals(id)) {
                        throw new AppException(400, "SELF_LOCKOUT", "Không thể tự thay đổi vai trò của chính mình");
                    }
                    List<UUID> roleIds = roleIdsByCodes(request.roleCodes());
                    boolean currentlyAdmin = userDao.hasAdminRole(id);
                    boolean retainsAdmin = request.roleCodes().contains("ADMIN");
                    if (currentlyAdmin && !retainsAdmin && userDao.countOtherActiveAdmins(id) == 0) {
                        throw lastAdmin();
                    }
                    setRoles(id, roleIds, actorId);
                }
                userDao.updateProfile(id, request.fullName(), request.email(),
                        request.organizationIdPresent(), request.organizationId());
                return null;
            });
        } catch (DuplicateKeyException exception) {
            throw uniqueConflict(exception);
        }
        userContextService.invalidate(id);
        return get(id);
    }

    public void delete(UUID actorId, UUID id) {
        try {
            transactions.execute(actorId, "Xóa tài khoản", () -> {
                lockUser(id);
                if (actorId.equals(id)) {
                    throw new AppException(400, "SELF_DELETE", "Không thể tự xóa tài khoản của chính mình");
                }
                if (userDao.hasAdminRole(id) && userDao.countOtherActiveAdmins(id) == 0) {
                    throw lastAdmin();
                }
                if (userDao.delete(id) == 0) {
                    throw AppException.notFound("Không tìm thấy người dùng");
                }
                return null;
            });
        } catch (DataIntegrityViolationException exception) {
            if (!isForeignKeyViolation(exception)) {
                throw exception;
            }
            throw new AppException(
                    409,
                    "USER_IN_USE",
                    "Không thể xóa tài khoản vì đang được lịch sử hoặc dữ liệu nghiệp vụ tham chiếu");
        }
        userContextService.invalidate(id);
    }

    public ResetPasswordResult resetPassword(UUID actorId, UUID id, String newPassword) {
        String password = newPassword == null ? temporaryPassword() : newPassword;
        transactions.execute(actorId, "Quản trị viên đặt lại mật khẩu", () -> {
            int updated = userDao.updatePassword(id, passwordEncoder.encode(password));
            if (updated == 0) {
                throw AppException.notFound("Không tìm thấy người dùng");
            }
            return null;
        });
        userContextService.invalidate(id);
        if (newPassword != null) {
            return new ResetPasswordResult(true, null, null);
        }
        return new ResetPasswordResult(
                false, password, "Hãy gửi mật khẩu này cho người dùng. Hệ thống sẽ không hiển thị lại.");
    }

    private List<UUID> roleIdsByCodes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        List<UserRoleRecord> found = userDao.findRolesByCodes(codes);
        List<String> missing = codes.stream()
                .filter(code -> found.stream().noneMatch(r -> r.code().equals(code))).toList();
        if (!missing.isEmpty()) {
            throw new AppException(400, "VALIDATION_ERROR", "Vai trò không tồn tại",
                    List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail(
                            "role_codes", "Không có: " + String.join(", ", missing))));
        }
        return found.stream().map(UserRoleRecord::id).toList();
    }

    private void setRoles(UUID userId, List<UUID> roleIds, UUID grantedBy) {
        userDao.replaceRoles(userId, roleIds, grantedBy);
    }

    private void lockUser(UUID id) {
        if (!userDao.lockUserAndAdminRole(id)) {
            throw AppException.notFound("Không tìm thấy người dùng");
        }
    }

    private AppException lastAdmin() {
        return new AppException(409, "LAST_ADMIN", "Phải còn ít nhất một quản trị viên (ADMIN) đang hoạt động");
    }

    private boolean isForeignKeyViolation(DataIntegrityViolationException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException && "23503".equals(sqlException.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private AppException uniqueConflict(DuplicateKeyException exception) {
        String message = exception.getMostSpecificCause().getMessage();
        String field = message != null && message.contains("email") ? "email" : "username";
        String label = field.equals("email") ? "Email đã được sử dụng" : "Tên đăng nhập đã tồn tại";
        return new AppException(409, "CONFLICT", label,
                List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail(field, "Đã tồn tại")));
    }

    private String temporaryPassword() {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        return "T" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) + RANDOM.nextInt(10);
    }

    public static class UpdateUserRequest {
        private String fullName;
        private String email;
        private UUID organizationId;
        private boolean organizationIdPresent;
        private List<String> roleCodes;

        @JsonProperty("full_name")
        public void setFullName(String fullName) {
            this.fullName = fullName;
        }

        @JsonProperty("email")
        public void setEmail(String email) {
            this.email = email;
        }

        @JsonProperty("organization_id")
        public void setOrganizationId(String organizationId) {
            this.organizationIdPresent = true;
            this.organizationId = organizationId == null ? null : UUID.fromString(organizationId);
        }

        @JsonProperty("role_codes")
        public void setRoleCodes(List<String> roleCodes) {
            this.roleCodes = roleCodes;
        }

        public String fullName() {
            return fullName;
        }

        public String email() {
            return email;
        }

        public UUID organizationId() {
            return organizationId;
        }

        public boolean organizationIdPresent() {
            return organizationIdPresent;
        }

        public List<String> roleCodes() {
            return roleCodes;
        }
    }
}
