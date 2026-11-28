package vn.aiot.biochar.dao;

import java.util.UUID;

public interface AuthDao {

    public record LoginCredential(UUID id, String username, String passwordHash, boolean active) {
    }

    LoginCredential findLoginCredential(String usernameOrEmail);

    String findPasswordHash(UUID userId);

    void updatePasswordHash(UUID userId, String passwordHash);
}
