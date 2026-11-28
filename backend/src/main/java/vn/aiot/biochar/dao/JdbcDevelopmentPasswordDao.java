package vn.aiot.biochar.dao;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDevelopmentPasswordDao implements DevelopmentPasswordDao {

    private final JdbcTemplate jdbcTemplate;

    public JdbcDevelopmentPasswordDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public int setMissingPasswordHashes(String passwordHash) {
        return jdbcTemplate.update(
                "UPDATE iam.users SET password_hash = ? WHERE password_hash IS NULL", passwordHash);
    }
}
