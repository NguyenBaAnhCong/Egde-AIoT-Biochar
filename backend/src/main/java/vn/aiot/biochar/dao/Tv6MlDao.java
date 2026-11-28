package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface Tv6MlDao {

    record ModelInput(
            String modelCode,
            String name,
            String taskType,
            String target,
            String algorithm,
            String description) {}

    record VersionInput(
            String version,
            UUID datasetVersionId,
            String framework,
            String quantization,
            String artifactUri,
            String artifactSha256,
            BigDecimal sizeKb,
            Map<String, Object> inputSchema,
            Map<String, Object> outputSchema,
            Map<String, Object> hyperparameters,
            String targetHardware,
            String minFirmwareVersion) {}

    record MetricInput(
            UUID datasetVersionId,
            String split,
            String environment,
            String metricName,
            BigDecimal metricValue,
            Map<String, Object> perClass) {}

    record InferenceInput(
            UUID modelVersionId,
            String gatewayCode,
            UUID nodeId,
            UUID plotId,
            OffsetDateTime inferredAt,
            String taskType,
            UUID inputRecordId,
            Long inputReadingId,
            Map<String, Object> inputFeatures,
            Map<String, Object> prediction,
            String predictedLabel,
            BigDecimal confidence,
            BigDecimal anomalyScore,
            Boolean isAnomaly,
            BigDecimal latencyMs,
            String groundTruthLabel) {}

    List<Map<String, Object>> models();

    Optional<Map<String, Object>> model(UUID modelId);

    Optional<UUID> modelIdByCode(String modelCode);

    List<Map<String, Object>> versions(UUID modelId);

    Optional<Map<String, Object>> modelVersion(UUID modelVersionId);

    UUID createModel(ModelInput input, UUID ownerId);

    UUID createVersion(UUID modelId, VersionInput input);

    void upsertMetrics(UUID modelVersionId, List<MetricInput> metrics);

    List<Map<String, Object>> acceptance(UUID modelVersionId);

    void approveVersion(UUID modelVersionId, UUID approverId);

    Optional<UUID> gatewayId(String gatewayCode);

    List<Map<String, Object>> inferenceResults(
            UUID modelVersionId, String gatewayCode, Boolean anomalous, int limit);

    void insertInferenceResults(List<InferenceInput> results);
}
