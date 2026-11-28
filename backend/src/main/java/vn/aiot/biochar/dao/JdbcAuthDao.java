package vn.aiot.biochar.dao;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuthDao implements AuthDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcAuthDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public LoginCredential findLoginCredential(String usernameOrEmail) {
        List<LoginCredential> users = jdbcTemplate.query("""
                SELECT user_id, username, password_hash, is_active
                  FROM iam.users
                 WHERE lower(username) = lower(?) OR lower(email) = lower(?)
                 LIMIT 1
                """, (rs, row) -> new LoginCredential(
                rs.getObject("user_id", UUID.class),
                rs.getString("username"),
                rs.getString("password_hash"),
                rs.getBoolean("is_active")), usernameOrEmail, usernameOrEmail);
        return users.isEmpty() ? null : users.getFirst();
    }

    @Override
    public String findPasswordHash(UUID userId) {
        return jdbcTemplate.queryForObject(
                "SELECT password_hash FROM iam.users WHERE user_id = ?", String.class, userId);
    }

    @Override
    public void updatePasswordHash(UUID userId, String passwordHash) {
        jdbcTemplate.update(
                "UPDATE iam.users SET password_hash = ? WHERE user_id = ?", passwordHash, userId);
    }


}
