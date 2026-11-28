package vn.aiot.biochar.modules.tv6;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.aiot.biochar.modules.auth.ApiKeyPrincipal;
import vn.aiot.biochar.modules.auth.AppUser;

final class Tv6Actor {

    private Tv6Actor() {}

    static UUID userId() {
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
}
