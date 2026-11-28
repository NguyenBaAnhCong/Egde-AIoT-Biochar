package vn.aiot.biochar.dao;

import java.util.UUID;
import vn.aiot.biochar.modules.auth.AppUser;

public interface UserContextDao {

    AppUser findById(UUID userId);
}
