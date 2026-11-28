package vn.aiot.biochar.modules.auth;

import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.AccessLogDao;
import vn.aiot.biochar.dao.AuthDao;

@Service
public class AuthService {

    private static final String DUMMY_HASH =
            "$2a$10$2b2qUe5c52Y3bZcjDqWxeO6lZ7E2N7pY2yB6bMuP3xk5LZ0ZsJc1G";

    private final AuthDao authDao;
    private final AccessLogDao accessLogDao;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserContextService userContextService;
    private final UserTransactionService userTransactionService;

    public AuthService(
            AuthDao authDao,
            AccessLogDao accessLogDao,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            UserContextService userContextService,
            UserTransactionService userTransactionService) {
        this.authDao = authDao;
        this.accessLogDao = accessLogDao;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userContextService = userContextService;
        this.userTransactionService = userTransactionService;
    }

    public LoginResult login(String username, String password, RequestMeta meta) {
        AuthDao.LoginCredential user = authDao.findLoginCredential(username);
        String hash = user == null || user.passwordHash() == null ? DUMMY_HASH : user.passwordHash();
        boolean passwordMatches = passwordEncoder.matches(password, hash);

        if (user == null || user.passwordHash() == null || !user.active() || !passwordMatches) {
            writeAccessLog(user == null ? null : user.id(), "LOGIN_FAILED",
                    "username=" + username, meta, 401);
            throw AppException.unauthorized("Sai tên đăng nhập hoặc mật khẩu");
        }

        AppUser context = userContextService.getRequired(user.id());
        if (context == null || !context.active()) {
            writeAccessLog(user.id(), "LOGIN_FAILED", "username=" + username, meta, 401);
            throw AppException.unauthorized("Sai tên đăng nhập hoặc mật khẩu");
        }
        writeAccessLog(user.id(), "LOGIN", "/auth/login", meta, 200);
        return new LoginResult(
                jwtService.createAccessToken(user.id()),
                jwtService.createRefreshToken(user.id()),
                jwtService.accessTtlSeconds(),
                UserView.from(context));
    }

    public RefreshResult refresh(String refreshToken) {
        UUID userId = jwtService.verifyRefreshToken(refreshToken);
        AppUser user = userContextService.getRequired(userId);
        if (user == null || !user.active()) {
            throw AppException.unauthorized("Tài khoản không tồn tại hoặc đã bị khóa");
        }
        return new RefreshResult(jwtService.createAccessToken(userId),
                jwtService.accessTtlSeconds(), UserView.from(user));
    }

    public UserView me(AppUser user) {
        return UserView.from(user);
    }

    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        AppUser context = userContextService.getRequired(userId);
        if (context == null || !context.active()) {
            throw AppException.unauthorized("Tài khoản không tồn tại hoặc đã bị khóa");
        }
        String currentHash = authDao.findPasswordHash(userId);
        if (currentHash == null || !passwordEncoder.matches(currentPassword, currentHash)) {
            throw new AppException(400, "VALIDATION_ERROR", "Mật khẩu hiện tại không đúng",
                    List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail(
                            "currentPassword", "Không đúng")));
        }
        String newHash = passwordEncoder.encode(newPassword);
        userTransactionService.execute(userId, "Người dùng tự đổi mật khẩu", () -> {
            authDao.updatePasswordHash(userId, newHash);
            return null;
        });
    }

    private void writeAccessLog(UUID userId, String action, String resource, RequestMeta meta, int status) {
        accessLogDao.recordLogin(
                userId, action, resource, meta.ipAddress(), meta.userAgent(), status);
    }

    public record RequestMeta(String ipAddress, String userAgent) {
    }

    public record LoginResult(
            String accessToken, String refreshToken, long expiresIn, UserView user) {
    }

    public record RefreshResult(String accessToken, long expiresIn, UserView user) {
    }

    public record UserView(
            UUID id, String username, String email, String fullName,
            List<String> roles, List<String> permissions) {

        static UserView from(AppUser user) {
            return new UserView(user.id(), user.username(), user.email(), user.fullName(),
                    user.roles(), user.permissions());
        }
    }
}
