package vn.aiot.biochar.modules.tv6;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dao.Tv6MlDao.InferenceInput;
import vn.aiot.biochar.dao.Tv6MlDao.MetricInput;
import vn.aiot.biochar.dao.Tv6MlDao.ModelInput;
import vn.aiot.biochar.dao.Tv6MlDao.VersionInput;

@RestController
@RequestMapping("/api/v1/ml")
public class Tv6MlController {

    private final Tv6MlService service;

    public Tv6MlController(Tv6MlService service) {
        this.service = service;
    }

    @GetMapping("/models")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<List<Map<String, Object>>> models() {
        return ApiResponse.of(service.models());
    }

    @GetMapping("/models/{modelId}")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<Map<String, Object>> model(@PathVariable UUID modelId) {
        return ApiResponse.of(service.model(modelId));
    }

    @PostMapping("/models")
    @PreAuthorize("hasAuthority('ml.write')")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> createModel(
            @Valid @RequestBody ModelRequest request) {
        UUID modelId = service.createModel(request.toInput(), Tv6Actor.userId());
        return ResponseEntity.created(URI.create("/api/v1/ml/models/" + modelId))
                .body(ApiResponse.of(Map.of("model_id", modelId)));
    }

    @PostMapping("/models/{modelId}/versions")
    @PreAuthorize("hasAuthority('ml.write')")
    public ResponseEntity<ApiResponse<Map<String, UUID>>> createVersion(
            @PathVariable UUID modelId, @Valid @RequestBody VersionRequest request) {
        UUID versionId = service.createVersion(modelId, request.toInput(), Tv6Actor.userId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.of(Map.of("model_version_id", versionId)));
    }

    @PostMapping("/versions/{versionId}/metrics")
    @PreAuthorize("hasAuthority('ml.write')")
    public ApiResponse<Map<String, Integer>> saveMetrics(
            @PathVariable UUID versionId, @Valid @RequestBody MetricsRequest request) {
        List<MetricInput> metrics = request.metrics().stream().map(MetricRequest::toInput).toList();
        service.upsertMetrics(versionId, metrics, Tv6Actor.userId());
        return ApiResponse.of(Map.of("saved", metrics.size()));
    }

    @GetMapping("/versions/{versionId}/acceptance")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<List<Map<String, Object>>> acceptance(@PathVariable UUID versionId) {
        return ApiResponse.of(service.acceptance(versionId));
    }

    @PostMapping("/versions/{versionId}/approve")
    @PreAuthorize("hasAuthority('ml.approve')")
    public ApiResponse<Map<String, String>> approve(@PathVariable UUID versionId) {
        service.approve(versionId, Tv6Actor.userId());
        return ApiResponse.of(Map.of("status", "APPROVED"));
    }

    @GetMapping("/inference-results")
    @PreAuthorize("hasAuthority('ml.read')")
    public ApiResponse<List<Map<String, Object>>> inferenceResults(
            @RequestParam(required = false) UUID modelVersionId,
            @RequestParam(required = false) String gatewayCode,
            @RequestParam(required = false) Boolean anomalous,
            @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.of(service.inferenceResults(modelVersionId, gatewayCode, anomalous, limit));
    }

    @PostMapping("/inference-results")
    @PreAuthorize("hasAuthority('ml.write') or hasAuthority('SCOPE_ml.inference')")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> recordInferenceResults(
            @Valid @RequestBody InferenceBatchRequest request) {
        List<InferenceInput> results = request.results().stream().map(InferenceRequest::toInput).toList();
        int saved = service.recordInferenceResults(results, Tv6Actor.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(Map.of("saved", saved)));
    }

    public record ModelRequest(
            @JsonProperty("model_code") @NotBlank @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9._-]+$")
                    String modelCode,
            @NotBlank @Size(max = 255) String name,
            @JsonProperty("task_type") @NotBlank String taskType,
            @NotBlank @Size(max = 64) String target,
            @Size(max = 64) String algorithm,
            String description) {
        ModelInput toInput() {
            return new ModelInput(modelCode, name, taskType, target, algorithm, description);
        }
    }

    public record VersionRequest(
            @NotBlank @Size(max = 32) String version,
            @JsonProperty("dataset_version_id") UUID datasetVersionId,
            @NotBlank String framework,
            String quantization,
            @JsonProperty("artifact_uri") @NotBlank String artifactUri,
            @JsonProperty("artifact_sha256") @NotBlank
                    @Pattern(regexp = "(?i)^[0-9a-f]{64}$") String artifactSha256,
            @JsonProperty("size_kb") @Positive BigDecimal sizeKb,
            @JsonProperty("input_schema") Map<String, Object> inputSchema,
            @JsonProperty("output_schema") Map<String, Object> outputSchema,
            Map<String, Object> hyperparameters,
            @JsonProperty("target_hardware") @Size(max = 64) String targetHardware,
            @JsonProperty("min_firmware_version") @Size(max = 32) String minFirmwareVersion) {
        VersionInput toInput() {
            return new VersionInput(version, datasetVersionId, framework, quantization, artifactUri,
                    artifactSha256, sizeKb, inputSchema, outputSchema, hyperparameters,
                    targetHardware, minFirmwareVersion);
        }
    }

    public record MetricsRequest(@NotEmpty @Size(max = 64) List<@Valid MetricRequest> metrics) {}

    public record MetricRequest(
            @JsonProperty("dataset_version_id") UUID datasetVersionId,
            @NotBlank String split,
            @NotBlank String environment,
            @JsonProperty("metric_name") @NotBlank String metricName,
            @JsonProperty("metric_value") @NotNull BigDecimal metricValue,
            @JsonProperty("per_class") Map<String, Object> perClass) {
        MetricInput toInput() {
            return new MetricInput(datasetVersionId, split, environment, metricName, metricValue, perClass);
        }
    }

    public record InferenceBatchRequest(@NotEmpty @Size(max = 500) List<@Valid InferenceRequest> results) {}

    public record InferenceRequest(
            @JsonProperty("model_version_id") @NotNull UUID modelVersionId,
            @JsonProperty("gateway_code") @NotBlank @Size(max = 32) String gatewayCode,
            @JsonProperty("node_id") UUID nodeId,
            @JsonProperty("plot_id") UUID plotId,
            @JsonProperty("inferred_at") @NotNull OffsetDateTime inferredAt,
            @JsonProperty("task_type") @NotBlank String taskType,
            @JsonProperty("input_record_id") UUID inputRecordId,
            @JsonProperty("input_reading_id") @PositiveOrZero Long inputReadingId,
            @JsonProperty("input_features") Map<String, Object> inputFeatures,
            @NotNull Map<String, Object> prediction,
            @JsonProperty("predicted_label") @Size(max = 32) String predictedLabel,
            @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal confidence,
            @JsonProperty("anomaly_score") BigDecimal anomalyScore,
            @JsonProperty("is_anomaly") Boolean isAnomaly,
            @JsonProperty("latency_ms") @DecimalMin("0.0") BigDecimal latencyMs,
            @JsonProperty("ground_truth_label") @Size(max = 32) String groundTruthLabel) {
        InferenceInput toInput() {
            return new InferenceInput(modelVersionId, gatewayCode, nodeId, plotId, inferredAt,
                    taskType, inputRecordId, inputReadingId, inputFeatures, prediction, predictedLabel,
                    confidence, anomalyScore, isAnomaly, latencyMs, groundTruthLabel);
        }
    }
}
