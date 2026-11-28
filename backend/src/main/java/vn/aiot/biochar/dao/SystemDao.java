package vn.aiot.biochar.dao;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

public interface SystemDao {

    public record MigrationRecord(String filename, Timestamp appliedAt) {
    }

    Map<String, Object> databaseInfo();

    Map<String, Object> counts();

    List<MigrationRecord> migrations();

    boolean migrationTableExists();

    Map<String, Object> health();
}
