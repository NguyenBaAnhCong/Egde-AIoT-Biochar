package vn.aiot.biochar.dao;

import java.util.List;
import java.util.UUID;
import vn.aiot.biochar.dto.UserPage;
import vn.aiot.biochar.dto.UserRoleRecord;
import vn.aiot.biochar.dto.UserView;

public interface UserDao {

    UserPage findPage(
        String query, Boolean active, String role, int page, int limit);

    UserView findById(UUID id);

    UUID insert(
        String username, String email, String fullName, String passwordHash, UUID organizationId);

    void updateProfile(
        UUID id, String fullName, String email, boolean organizationIdPresent, UUID organizationId);

    void setActive(UUID id, boolean active);

    int updatePassword(UUID id, String passwordHash);

    List<String> permissions(UUID userId);

    List<UserRoleRecord> findRolesByCodes(List<String> codes);

    void replaceRoles(UUID userId, List<UUID> roleIds, UUID grantedBy);

    boolean lockUserAndAdminRole(UUID id);

    boolean hasAdminRole(UUID userId);

    int countOtherActiveAdmins(UUID excludedId);
}
