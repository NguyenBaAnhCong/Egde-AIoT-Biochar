package vn.aiot.biochar.modules.auth;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.dao.UserContextDao;

@Service
public class UserContextService {

    private static final long CACHE_TTL_MILLIS = 15_000;
    private final UserContextDao userContextDao;
    private final Map<UUID, CachedContext> cache = new ConcurrentHashMap<>();

    public UserContextService(UserContextDao userContextDao) {
        this.userContextDao = userContextDao;
    }

    public AppUser getRequired(UUID userId) {
        CachedContext cached = cache.get(userId);
        if (cached != null && Instant.now().toEpochMilli() - cached.cachedAt() < CACHE_TTL_MILLIS) {
            return cached.user();
        }

        AppUser user = userContextDao.findById(userId);
        if (user == null) {
            cache.remove(userId);
            return null;
        }
        cache.put(userId, new CachedContext(user, Instant.now().toEpochMilli()));
        return user;
    }

    public void invalidate(UUID userId) {
        if (userId == null) {
            cache.clear();
        } else {
            cache.remove(userId);
        }
    }

    private record CachedContext(AppUser user, long cachedAt) {
    }
}
