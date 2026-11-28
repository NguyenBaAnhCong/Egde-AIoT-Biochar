package vn.aiot.biochar.dao;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface DatasetDao {

    Long countDatasets(String query, String purpose);

    List<Map<String, Object>> datasets(String query, String purpose, int limit, long offset);

    List<Map<String, Object>> dataset(UUID datasetId);

    Map<String, Object> createDataset(
        String code, String name, String purpose, UUID siteId, UUID experimentId,
        UUID actorId, int minimum, String description);

    List<Map<String, Object>> versions(UUID datasetId);

    List<Map<String, Object>> lockDataset(UUID datasetId);

    Integer nextVersion(UUID datasetId);

    Map<String, Object> createVersion(
        UUID datasetId, Integer nextVersion, OffsetDateTime from, OffsetDateTime to,
        String aggregation, String splitStrategy, String ratioJson, int seed,
        UUID actorId, String notes);

    List<Map<String, Object>> readiness(UUID versionId);

    Integer buildVersion(UUID versionId);

    String freezeVersion(UUID versionId);

    List<Map<String, Object>> labels();

    List<Map<String, Object>> distribution(UUID versionId);

    Long countRecords(UUID versionId, String split, Boolean valid, Boolean labeled);

    List<Map<String, Object>> records(
        UUID versionId, String split, Boolean valid, Boolean labeled, int limit, long offset);

    List<Map<String, Object>> label(UUID labelId);

    List<Map<String, Object>> record(UUID versionId, UUID recordId);

    int assignLabel(UUID labelId, String labelSource, UUID versionId, UUID recordId);

    void refreshLabeledCount(UUID versionId);

    void auditLabel(
        Object datasetId, UUID recordId, Object oldLabelId, Object oldLabelSource,
        UUID labelId, String labelSource, UUID actorId);

    List<Map<String, Object>> exportRecords(UUID versionId);
}
