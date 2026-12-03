package vn.aiot.biochar.mapper;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import vn.aiot.biochar.common.util.Tv6Text;
import vn.aiot.biochar.dto.request.DeploymentProgressRequest;
import vn.aiot.biochar.dto.request.InferenceRequest;
import vn.aiot.biochar.dto.request.ModelMetricRequest;
import vn.aiot.biochar.dto.request.ModelRequest;
import vn.aiot.biochar.dto.request.ModelVersionRequest;
import vn.aiot.biochar.dto.request.OtaPackageRequest;
import vn.aiot.biochar.dto.response.DeploymentEventDto;
import vn.aiot.biochar.dto.response.InferenceResultDto;
import vn.aiot.biochar.dto.response.ModelAcceptanceDto;
import vn.aiot.biochar.dto.response.ModelDetailDto;
import vn.aiot.biochar.dto.response.ModelDto;
import vn.aiot.biochar.dto.response.ModelVersionDto;
import vn.aiot.biochar.dto.response.OtaAgentTaskDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDto;
import vn.aiot.biochar.dto.response.OtaKpiDto;
import vn.aiot.biochar.dto.response.OtaPackageDetailDto;
import vn.aiot.biochar.dto.response.OtaPackageDto;
import vn.aiot.biochar.entity.DeploymentEvent;
import vn.aiot.biochar.entity.InferenceResult;
import vn.aiot.biochar.entity.Model;
import vn.aiot.biochar.entity.ModelAcceptance;
import vn.aiot.biochar.entity.ModelMetric;
import vn.aiot.biochar.entity.ModelVersion;
import vn.aiot.biochar.entity.OtaAgentTask;
import vn.aiot.biochar.entity.OtaDeployment;
import vn.aiot.biochar.entity.OtaKpi;
import vn.aiot.biochar.entity.OtaPackage;
import vn.aiot.biochar.wrapper.DeploymentProgress;

/**
 * Chuyển đổi request DTO → entity và entity → response DTO cho TV6.
 * Khi chuyển request → entity, chuỗi được chuẩn hoá (trim, viết hoa mã enum, SHA-256 viết thường).
 */
public final class Tv6Mapper {

    private Tv6Mapper() {
    }

    // ---------- request → entity ----------

    public static Model toEntity(ModelRequest request, UUID ownerId) {
        return new Model(null, request.modelCode().trim(), request.name().trim(), Tv6Text.upper(request.taskType()),
                request.target().trim(), Tv6Text.trimToNull(request.algorithm()),
                Tv6Text.trimToNull(request.description()), ownerId, null, null, null);
    }

    public static ModelVersion toEntity(UUID modelId, ModelVersionRequest request) {
        return new ModelVersion(null, modelId, null, null, request.version().trim(), request.datasetVersionId(),
                Tv6Text.upper(request.framework()),
                request.quantization() == null ? null : Tv6Text.upper(request.quantization()),
                request.artifactUri().trim(), request.artifactSha256().toLowerCase(Locale.ROOT), request.sizeKb(),
                request.inputSchema(), request.outputSchema(), request.hyperparameters(),
                Tv6Text.trimToNull(request.targetHardware()), Tv6Text.trimToNull(request.minFirmwareVersion()),
                null, null, null, null, null, null, null, null, null, null, null);
    }

    public static ModelMetric toEntity(ModelMetricRequest request) {
        return new ModelMetric(null, request.datasetVersionId(), Tv6Text.upper(request.split()),
                Tv6Text.upper(request.environment()), Tv6Text.upper(request.metricName()), request.metricValue(),
                request.perClass());
    }

    public static InferenceResult toEntity(InferenceRequest request) {
        return new InferenceResult(null, request.modelVersionId(), null, null, null, request.gatewayCode(),
                request.nodeId(), request.plotId(), request.inferredAt(), Tv6Text.upper(request.taskType()),
                request.inputRecordId(), request.inputReadingId(), request.inputFeatures(), request.prediction(),
                request.predictedLabel(), request.confidence(), request.anomalyScore(), request.isAnomaly(),
                request.latencyMs(), request.groundTruthLabel(), null);
    }

    public static OtaPackage toEntity(OtaPackageRequest request, UUID createdBy) {
        List<String> hardware = request.compatibleHardware().stream().map(String::trim).distinct().toList();
        return new OtaPackage(null, request.packageCode().trim(), Tv6Text.upper(request.packageType()),
                request.modelVersionId(), null, null, null, null, request.version().trim(),
                request.artifactUri().trim(), request.sha256().toLowerCase(Locale.ROOT),
                Tv6Text.trimToNull(request.signature()), request.sizeBytes(), hardware,
                Tv6Text.trimToNull(request.minFirmwareVersion()), Tv6Text.trimToNull(request.releaseNotes()),
                null, createdBy, null);
    }

    public static DeploymentProgress toProgress(DeploymentProgressRequest request) {
        return new DeploymentProgress(request.status(), request.progressPct(), request.integrityOk(),
                request.compatibilityOk(), request.message(), request.sha256());
    }

    // ---------- entity → response ----------

    public static ModelDto toDto(Model model) {
        return new ModelDto(model.modelId(), model.modelCode(), model.name(), model.taskType(), model.target(),
                model.algorithm(), model.description(), model.createdAt(), model.versionCount(),
                model.latestVersionAt());
    }

    public static ModelDetailDto toDetailDto(Model model, List<ModelVersion> versions) {
        return new ModelDetailDto(model.modelId(), model.modelCode(), model.name(), model.taskType(),
                model.target(), model.algorithm(), model.description(), model.createdAt(),
                versions.stream().map(Tv6Mapper::toDto).toList());
    }

    public static ModelVersionDto toDto(ModelVersion version) {
        return new ModelVersionDto(version.modelVersionId(), version.modelId(), version.version(),
                version.datasetVersionId(), version.framework(), version.quantization(), version.artifactUri(),
                version.artifactSha256(), version.sizeKb(), version.targetHardware(), version.minFirmwareVersion(),
                version.status(), version.trainedAt(), version.approvedBy(), version.approvedAt(),
                version.createdAt(), version.accuracy(), version.precision(), version.recall(), version.f1(),
                version.latencyMsP95(), version.passed(), version.inputSchema(), version.outputSchema(),
                version.hyperparameters());
    }

    public static ModelAcceptanceDto toDto(ModelAcceptance acceptance) {
        return new ModelAcceptanceDto(acceptance.modelCode(), acceptance.taskType(), acceptance.version(),
                acceptance.status(), acceptance.modelVersionId(), acceptance.accuracy(), acceptance.precision(),
                acceptance.recall(), acceptance.f1(), acceptance.inferenceCount(), acceptance.latencyMsAvg(),
                acceptance.latencyMsP95(), acceptance.accuracyOk(), acceptance.precisionOk(),
                acceptance.recallOk(), acceptance.f1Ok(), acceptance.latencyOk(), acceptance.passed());
    }

    public static InferenceResultDto toDto(InferenceResult result) {
        return new InferenceResultDto(result.inferenceId(), result.modelVersionId(), result.modelCode(),
                result.modelVersion(), result.gatewayId(), result.gatewayCode(), result.nodeId(), result.plotId(),
                result.inferredAt(), result.taskType(), result.inputRecordId(), result.inputReadingId(),
                result.predictedLabel(), result.confidence(), result.anomalyScore(), result.isAnomaly(),
                result.latencyMs(), result.groundTruthLabel(), result.receivedAt(), result.inputFeatures(),
                result.prediction());
    }

    public static OtaPackageDto toDto(OtaPackage otaPackage) {
        return new OtaPackageDto(otaPackage.packageId(), otaPackage.packageCode(), otaPackage.packageType(),
                otaPackage.modelVersionId(), otaPackage.modelCode(), otaPackage.modelVersion(),
                otaPackage.version(), otaPackage.artifactUri(), otaPackage.sha256(), otaPackage.signature(),
                otaPackage.sizeBytes(), otaPackage.minFirmwareVersion(), otaPackage.releaseNotes(),
                otaPackage.status(), otaPackage.createdBy(), otaPackage.createdAt(), otaPackage.compatibleHardware());
    }

    public static OtaPackageDetailDto toDetailDto(OtaPackage otaPackage) {
        return new OtaPackageDetailDto(otaPackage.packageId(), otaPackage.packageCode(), otaPackage.packageType(),
                otaPackage.modelVersionId(), otaPackage.modelCode(), otaPackage.modelVersion(),
                otaPackage.modelVersionStatus(), otaPackage.modelArtifactSha256(), otaPackage.version(),
                otaPackage.artifactUri(), otaPackage.sha256(), otaPackage.signature(), otaPackage.sizeBytes(),
                otaPackage.minFirmwareVersion(), otaPackage.releaseNotes(), otaPackage.status(),
                otaPackage.createdBy(), otaPackage.createdAt(), otaPackage.compatibleHardware());
    }

    public static OtaKpiDto toDto(OtaKpi kpi) {
        return new OtaKpiDto(kpi.packageType(), kpi.finished(), kpi.succeeded(), kpi.successRatePct(),
                kpi.avgDurationMin(), kpi.maxDurationMin(), kpi.over10Min());
    }

    public static OtaDeploymentDto toDto(OtaDeployment deployment) {
        return new OtaDeploymentDto(deployment.deploymentId(), deployment.packageId(), deployment.packageCode(),
                deployment.packageType(), deployment.packageVersion(), deployment.artifactUri(),
                deployment.sha256(), deployment.sizeBytes(), deployment.modelVersionId(), deployment.gatewayId(),
                deployment.gatewayCode(), deployment.hardwareModel(), deployment.nodeId(), deployment.nodeCode(),
                deployment.previousPackageId(), deployment.attemptNo(), deployment.status(),
                deployment.progressPct(), deployment.integrityOk(), deployment.compatibilityOk(),
                deployment.startedAt(), deployment.finishedAt(), deployment.durationS(), deployment.errorMessage(),
                deployment.initiatedBy(), deployment.createdAt());
    }

    public static OtaDeploymentDetailDto toDetailDto(OtaDeployment deployment, List<DeploymentEvent> events) {
        return new OtaDeploymentDetailDto(deployment.deploymentId(), deployment.packageId(),
                deployment.packageCode(), deployment.packageType(), deployment.packageVersion(),
                deployment.artifactUri(), deployment.sha256(), deployment.sizeBytes(),
                deployment.compatibleHardware(), deployment.minFirmwareVersion(), deployment.modelVersionId(),
                deployment.gatewayId(), deployment.gatewayCode(), deployment.hardwareModel(),
                deployment.firmwareVersion(), deployment.nodeId(), deployment.nodeCode(), deployment.mcuModel(),
                deployment.nodeFirmwareVersion(), deployment.previousPackageId(), deployment.attemptNo(),
                deployment.status(), deployment.progressPct(), deployment.integrityOk(),
                deployment.compatibilityOk(), deployment.startedAt(), deployment.finishedAt(),
                deployment.durationS(), deployment.errorMessage(), deployment.initiatedBy(),
                deployment.createdAt(), deployment.rollbackSuccess(),
                events.stream().map(Tv6Mapper::toDto).toList());
    }

    public static DeploymentEventDto toDto(DeploymentEvent event) {
        return new DeploymentEventDto(event.eventId(), event.deploymentId(), event.fromStatus(), event.toStatus(),
                event.progressPct(), event.message(), event.occurredAt());
    }

    public static OtaAgentTaskDto toDto(OtaAgentTask task) {
        return new OtaAgentTaskDto(task.deploymentId(), task.status(), task.progressPct(), task.gatewayId(),
                task.gatewayCode(), task.hardwareModel(), task.firmwareVersion(), task.nodeId(), task.mcuModel(),
                task.nodeFirmwareVersion(), task.packageId(), task.packageCode(), task.packageType(),
                task.modelVersionId(), task.version(), task.artifactUri(), task.sha256(), task.sizeBytes(),
                task.minFirmwareVersion(), task.previousPackageId(), task.previousPackageCode(),
                task.previousPackageType(), task.previousModelVersionId(), task.previousVersion(),
                task.previousArtifactUri(), task.previousSha256(), task.previousSizeBytes(),
                task.previousMinFirmwareVersion(), task.compatibleHardware(), task.previousCompatibleHardware());
    }
}
