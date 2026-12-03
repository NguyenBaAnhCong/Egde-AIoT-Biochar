package vn.aiot.biochar.dao;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccessLogDao implements AccessLogDao {

    private static final Logger log = LoggerFactory.getLogger(AccessLogDao.class);

    private final JdbcTemplate jdbcTemplate;

    public JdbcAccessLogDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void recordLogin(
            UUID userId, String action, String resource, String ipAddress, String userAgent, int status) {
        try {
            jdbcTemplate.update("""
                    INSERT INTO audit.access_logs
                        (user_id, action, resource, http_method, status_code, ip_address, user_agent)
                    VALUES (?, ?, ?, ?, ?, ?::inet, ?)
                    """, userId, action,
                    resource == null ? null : resource.substring(0, Math.min(200, resource.length())),
                    "POST", status, ipAddress, userAgent);
        } catch (RuntimeException exception) {
            log.warn("Không ghi được access_logs cho hành động {}", action, exception);
        }
    }

    @Override
    public void recordApiCall(
            UUID userId, UUID apiKeyId, String action, String resource, String method, int status,
            String ipAddress, String userAgent) {
        try {
            jdbcTemplate.update("""
                    INSERT INTO audit.access_logs
                        (user_id, api_key_id, action, resource, http_method, status_code, ip_address, user_agent)
                    VALUES (?, ?, ?, ?, ?, ?, ?::inet, ?)
                    """, userId, apiKeyId, action, resource, method, status, ipAddress, userAgent);
        } catch (RuntimeException exception) {
            log.warn("Không ghi được access_logs cho {} {}", method, resource, exception);
        }
    }
}
