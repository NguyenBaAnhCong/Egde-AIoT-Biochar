package vn.aiot.biochar.common.util;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.aiot.biochar.modules.auth.ApiKeyPrincipal;
import vn.aiot.biochar.modules.auth.AppUser;

/**
 * Lấy id người dùng (hoặc chủ API key của gateway) đang thực hiện request.
 */
public final class Tv6Actor {

    private Tv6Actor() {
    }

    public static UUID userId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AppUser user) {
            return user.id();
        }
        if (principal instanceof ApiKeyPrincipal apiKey) {
            return apiKey.ownerUserId();
        }
        return null;
    }

    public static UUID apiKeyId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof ApiKeyPrincipal apiKey ? apiKey.id() : null;
    }
}
