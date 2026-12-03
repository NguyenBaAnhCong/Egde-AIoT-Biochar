package vn.aiot.biochar.modules.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.aiot.biochar.dao.AccessLogDao;

@Component
public class AccessLogFilter extends OncePerRequestFilter {

    private static final long ERROR_SAMPLE_MILLIS = 60_000;
    private static final int MAX_TRACKED_SAMPLES = 10_000;

    private final AccessLogDao accessLogDao;
    private final long apiKeySampleMillis;
    private final ConcurrentMap<String, Long> lastSampledLog = new ConcurrentHashMap<>();

    public AccessLogFilter(
            AccessLogDao accessLogDao,
            @Value("${app.audit.api-key-sample-seconds:300}") long apiKeySampleSeconds) {
        this.accessLogDao = accessLogDao;
        this.apiKeySampleMillis = Math.max(1, apiKeySampleSeconds) * 1_000;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } finally {
            writeLogIfNeeded(request, response);
        }
    }

    private void writeLogIfNeeded(HttpServletRequest request, HttpServletResponse response) {
        String path = request.getRequestURI();
        int status = response.getStatus();
        String action = actionFor(request, response, status);
        if (action == null) {
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication == null || !authentication.isAuthenticated()
                ? null
                : authentication.getPrincipal();
        boolean userRequest = principal instanceof AppUser;
        boolean apiKeyRequest = principal instanceof ApiKeyPrincipal;
        boolean denied = status == 401 || status == 403;
        if (!userRequest && !apiKeyRequest && !denied && !"LOGIN_FAILED".equals(action)) {
            return;
        }

        java.util.UUID userId = userRequest ? ((AppUser) principal).id() : null;
        ApiKeyPrincipal apiKey = apiKeyRequest ? (ApiKeyPrincipal) principal : null;
        long now = Instant.now().toEpochMilli();
        if (apiKey != null && "API_CALL".equals(action)
                && !shouldSampleApiKey(apiKey.id(), status, now)) {
            return;
        }
        if (!userRequest && !apiKeyRequest && (denied || "LOGIN_FAILED".equals(action))
                && !shouldSampleAnonymousDenial(request.getRemoteAddr(), status, now)) {
            return;
        }

        String resource = path.length() > 300 ? path.substring(0, 300) : path;
        String userAgent = request.getHeader("User-Agent");
        if (userAgent != null && userAgent.length() > 500) {
            userAgent = userAgent.substring(0, 500);
        }
        accessLogDao.recordApiCall(
                userId, apiKey == null ? null : apiKey.id(), action, resource, request.getMethod(),
                status, request.getRemoteAddr(), userAgent);
    }

    private String actionFor(
            HttpServletRequest request, HttpServletResponse response, int status) {
        String path = request.getRequestURI();
        if (path.equals("/api/v1/auth/login")) {
            return status == 429 ? "LOGIN_FAILED" : null;
        }
        if (status == 401 || status == 403) {
            return "API_CALL";
        }
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            String disposition = response.getHeader("Content-Disposition");
            if (disposition != null && disposition.toLowerCase(Locale.ROOT).contains("attachment")) {
                return path.toLowerCase(Locale.ROOT).contains("/export") ? "EXPORT" : "DOWNLOAD";
            }
        }
        boolean isWrite = !"GET".equalsIgnoreCase(request.getMethod())
                && !"HEAD".equalsIgnoreCase(request.getMethod())
                && !"OPTIONS".equalsIgnoreCase(request.getMethod());
        return isWrite || status >= 400 ? "API_CALL" : null;
    }

    private boolean shouldSampleApiKey(java.util.UUID keyId, int status, long now) {
        String sampleKey = keyId + "|" + (status >= 400 ? status : "ok");
        long interval = status >= 400 ? ERROR_SAMPLE_MILLIS : apiKeySampleMillis;
        return shouldSample(sampleKey, interval, now);
    }

    private boolean shouldSampleAnonymousDenial(String ipAddress, int status, long now) {
        return shouldSample("anonymous|" + ipAddress + "|" + status, ERROR_SAMPLE_MILLIS, now);
    }

    private boolean shouldSample(String sampleKey, long interval, long now) {
        String effectiveKey = sampleKey;
        if (!lastSampledLog.containsKey(effectiveKey) && lastSampledLog.size() >= MAX_TRACKED_SAMPLES) {
            lastSampledLog.entrySet().removeIf(entry -> now - entry.getValue() >= apiKeySampleMillis);
        }
        if (!lastSampledLog.containsKey(effectiveKey) && lastSampledLog.size() >= MAX_TRACKED_SAMPLES) {
            effectiveKey = "overflow|" + (interval == ERROR_SAMPLE_MILLIS ? "errors" : "regular");
        }
        String key = effectiveKey;
        boolean[] allowed = {false};
        lastSampledLog.compute(key, (sampleKeyValue, previous) -> {
            if (previous == null || now - previous >= interval) {
                allowed[0] = true;
                return now;
            }
            return previous;
        });
        return allowed[0];
    }
}
