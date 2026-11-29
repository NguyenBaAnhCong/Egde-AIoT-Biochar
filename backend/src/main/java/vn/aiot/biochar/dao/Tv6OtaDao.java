package vn.aiot.biochar.dao;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface Tv6OtaDao {

    record PackageInput(
            String packageCode,
            String packageType,
            UUID modelVersionId,
            String version,
            String artifactUri,
            String sha256,
            String signature,
            long sizeBytes,
            List<String> compatibleHardware,
            String minFirmwareVersion,
            String releaseNotes) {}

    record DeploymentUpdate(
            String status,
            BigDecimal progressPct,
            Boolean integrityOk,
            Boolean compatibilityOk,
            String message,
            String sha256) {

        public DeploymentUpdate(String status, BigDecimal progressPct, Boolean integrityOk,
                                Boolean compatibilityOk, String message) {
            this(status, progressPct, integrityOk, compatibilityOk, message, null);
        }
    }

    List<Map<String, Object>> packages();

    List<Map<String, Object>> kpis();

    Optional<Map<String, Object>> packageById(UUID packageId);

    Optional<String> lockPackageStatus(UUID packageId);

    Optional<Map<String, Object>> gateway(String gatewayCode);

    Optional<Map<String, Object>> node(UUID nodeId, UUID gatewayId);

    Optional<Map<String, Object>> modelVersion(UUID modelVersionId);

    UUID createPackage(PackageInput input, UUID actorId);

    int updatePackageStatus(UUID packageId, String expectedStatus, String status);

    long countDeploymentsForPackage(UUID packageId);

    List<Map<String, Object>> deployments(String status, String gatewayCode);

    Optional<Map<String, Object>> deployment(UUID deploymentId);

    Optional<String> lockDeploymentStatus(UUID deploymentId);

    List<Map<String, Object>> deploymentEvents(UUID deploymentId);

    boolean hasRunningDeployment(String gatewayCode, UUID nodeId);

    Optional<UUID> createDeployment(UUID packageId, String gatewayCode, UUID nodeId, UUID actorId);

    int updateDeployment(UUID deploymentId, DeploymentUpdate update);

    int setRollbackResult(UUID deploymentId, Boolean success, String message);

    Optional<Map<String, Object>> nextPendingDeployment(String gatewayCode);

    void restoreFirmware(String gatewayCode, UUID nodeId, String version);
}
