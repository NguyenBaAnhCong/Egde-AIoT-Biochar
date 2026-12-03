package vn.aiot.biochar.modules.auth;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.aiot.biochar.dao.AccessLogDao;

class AccessLogFilterTest {

    private final AccessLogDao accessLogDao = mock(AccessLogDao.class);
    private final AccessLogFilter filter = new AccessLogFilter(accessLogDao, 300);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void logsSuccessfulAttachmentDownload() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticate(new AppUser(userId, "user", "user@example.test", "Test User", true,
                null, List.of("ADMIN"), List.of("audit.read")));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/tv5/reports/1/file");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setHeader("Content-Disposition", "attachment; filename=report.pdf");

        filter.doFilter(request, response, (req, res) -> { });

        verify(accessLogDao).recordApiCall(
                eq(userId), isNull(), eq("DOWNLOAD"), eq(request.getRequestURI()), eq("GET"), eq(200),
                eq("127.0.0.1"), isNull());
    }

    @Test
    void classifiesAttachmentExportSeparately() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticate(new AppUser(userId, "user", "user@example.test", "Test User", true,
                null, List.of("ADMIN"), List.of("dataset.read")));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/datasets/1/export.csv");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setHeader("Content-Disposition", "attachment; filename=data.csv");

        filter.doFilter(request, response, (req, res) -> { });

        verify(accessLogDao).recordApiCall(
                eq(userId), isNull(), eq("EXPORT"), eq(request.getRequestURI()), eq("GET"), eq(200),
                eq("127.0.0.1"), isNull());
    }

    @Test
    void doesNotLogOrdinarySuccessfulRead() throws Exception {
        authenticate(new AppUser(UUID.randomUUID(), "user", "user@example.test", "Test User", true,
                null, List.of("ADMIN"), List.of("dashboard.read")));

        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/dashboard/summary"),
                new MockHttpServletResponse(), (req, res) -> { });

        verifyNoInteractions(accessLogDao);
    }

    @Test
    void recordsAnonymousDeniedRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/private");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(401);

        filter.doFilter(request, response, (req, res) -> { });

        verify(accessLogDao).recordApiCall(
                isNull(), isNull(), eq("API_CALL"), eq(request.getRequestURI()), eq("GET"), eq(401),
                eq("127.0.0.1"), isNull());
    }

    @Test
    void doesNotDuplicateAuthenticationServiceLoginFailureLog() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(401);

        filter.doFilter(request, response, (req, res) -> { });

        verifyNoInteractions(accessLogDao);
    }

    @Test
    void recordsRateLimitedLoginAsFailedAttempt() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(429);

        filter.doFilter(request, response, (req, res) -> { });

        verify(accessLogDao).recordApiCall(
                isNull(), isNull(), eq("LOGIN_FAILED"), eq(request.getRequestURI()), eq("POST"), eq(429),
                eq("127.0.0.1"), isNull());
    }

    private void authenticate(AppUser user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
