package vn.aiot.biochar.modules.tv6;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.Tv6OtaDao;
import vn.aiot.biochar.dao.Tv6OtaDao.DeploymentUpdate;
import vn.aiot.biochar.dao.Tv6OtaDao.PackageInput;

@Service
public class Tv6OtaService {

    private static final Set<String> PACKAGE_TYPES = Set.of("MODEL", "FIRMWARE", "CONFIG");
    private static final Set<String> DEPLOYMENT_STATUSES = Set.of(
            "PENDING", "DOWNLOADING", "VERIFY", "ACTIVE", "FAILED", "ROLLBACK");
    private static final BigDecimal MAX_PROGRESS = BigDecimal.valueOf(100);

    private final Tv6OtaDao dao;
    private final UserTransactionService transactions;

    public Tv6OtaService(Tv6OtaDao dao, UserTransactionService transactions) {
        this.dao = dao;
        this.transactions = transactions;
    }

    public List<Map<String, Object>> packages() {
        return dao.packages();
    }

    public List<Map<String, Object>> kpis() {
        return dao.kpis();
    }

    public Map<String, Object> packageDetails(UUID packageId) {
        return dao.packageById(packageId)
                .orElseThrow(() -> AppException.notFound("Không tìm thấy gói OTA."));
    }

    public UUID createPackage(PackageInput input, UUID actorId) {
        String packageType = upper(input.packageType());
        if (!PACKAGE_TYPES.contains(packageType)) {
            throw AppException.badRequest("Loại gói OTA không hợp lệ.");
        }
        if (input.sha256() == null || !input.sha256().matches("(?i)^[0-9a-f]{64}$")) {
            throw AppException.badRequest("SHA-256 phải gồm đúng 64 ký tự hex.");
        }
        if (input.sizeBytes() <= 0) {
            throw AppException.badRequest("Kích thước gói phải lớn hơn 0.");
        }
        if (input.compatibleHardware() == null || input.compatibleHardware().isEmpty()
                || input.compatibleHardware().size() > 20
                || input.compatibleHardware().stream().anyMatch(value -> value == null || value.isBlank())) {
            throw AppException.badRequest("Hãy chỉ định từ 1 đến 20 hardware tương thích.");
        }
        if ("MODEL".equals(packageType)) {
            if (input.modelVersionId() == null) {
                throw AppException.badRequest("Gói MODEL phải liên kết với model version.");
            }
            Map<String, Object> modelVersion = dao.modelVersion(input.modelVersionId())
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy model version."));
            if (!Set.of("APPROVED", "DEPLOYED").contains(modelVersion.get("status"))) {
                throw AppException.conflict("Chỉ model version đã APPROVED hoặc DEPLOYED mới được đóng gói.");
            }
        } else if (input.modelVersionId() != null) {
            throw AppException.badRequest("Chỉ gói MODEL mới được liên kết với model version.");
        }
        if (input.minFirmwareVersion() != null && !validVersion(input.minFirmwareVersion())) {
            throw AppException.badRequest("min_firmware_version phải theo dạng số như 1.0.0.");
        }
        PackageInput normalized = new PackageInput(
                input.packageCode().trim(), packageType, input.modelVersionId(), input.version().trim(),
                input.artifactUri().trim(), input.sha256().toLowerCase(Locale.ROOT),
                trimToNull(input.signature()), input.sizeBytes(),
                input.compatibleHardware().stream().map(String::trim).distinct().toList(),
                trimToNull(input.minFirmwareVersion()), trimToNull(input.releaseNotes()));
        try {
            return transactions.execute(actorId, "tv6-create-ota-package",
                    () -> dao.createPackage(normalized, actorId));
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Mã gói OTA đã tồn tại.");
        }
    }

    public void releasePackage(UUID packageId, UUID actorId) {
        transactions.execute(actorId, "tv6-release-ota-package", () -> {
            dao.lockPackageStatus(packageId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy gói OTA."));
            Map<String, Object> packageInfo = packageDetails(packageId);
            if (!"DRAFT".equals(packageInfo.get("status"))) {
                throw AppException.conflict("Chỉ gói DRAFT mới được phát hành.");
            }
            if (packageInfo.get("compatible_hardware") == null
                    || ((List<?>) packageInfo.get("compatible_hardware")).isEmpty()) {
                throw AppException.conflict("Gói cần khai báo hardware tương thích trước khi phát hành.");
            }
            if ("MODEL".equals(packageInfo.get("package_type"))
                    && !Set.of("APPROVED", "DEPLOYED").contains(packageInfo.get("model_version_status"))) {
                throw AppException.conflict("Model version chưa được duyệt để phát hành OTA.");
            }
            if (dao.updatePackageStatus(packageId, "DRAFT", "RELEASED") == 0) {
                throw AppException.conflict("Trạng thái gói đã thay đổi.");
            }
            return null;
        });
    }

    public void revokePackage(UUID packageId, UUID actorId) {
        transactions.execute(actorId, "tv6-revoke-ota-package", () -> {
            dao.lockPackageStatus(packageId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy gói OTA."));
            Map<String, Object> packageInfo = packageDetails(packageId);
            if (!"RELEASED".equals(packageInfo.get("status"))) {
                throw AppException.conflict("Chỉ gói RELEASED mới được thu hồi.");
            }
            if (dao.countDeploymentsForPackage(packageId) > 0) {
                throw AppException.conflict("Không thể thu hồi gói đang được triển khai hoặc đã kích hoạt.");
            }
            if (dao.updatePackageStatus(packageId, "RELEASED", "REVOKED") == 0) {
                throw AppException.conflict("Trạng thái gói đã thay đổi.");
            }
            return null;
        });
    }

    public List<Map<String, Object>> deployments(String status, String gatewayCode) {
        String normalized = status == null || status.isBlank() ? null : upper(status);
        if (normalized != null && !DEPLOYMENT_STATUSES.contains(normalized)) {
            throw AppException.badRequest("Trạng thái triển khai OTA không hợp lệ.");
        }
        return dao.deployments(normalized, trimToNull(gatewayCode));
    }

    public Map<String, Object> deploymentDetails(UUID deploymentId) {
        Map<String, Object> deployment = dao.deployment(deploymentId)
                .orElseThrow(() -> AppException.notFound("Không tìm thấy đợt triển khai OTA."));
        deployment.put("events", dao.deploymentEvents(deploymentId));
        return deployment;
    }

    public UUID createDeployment(UUID packageId, String gatewayCode, UUID nodeId, UUID actorId) {
        return transactions.execute(actorId, "tv6-create-ota-deployment", () -> {
            String packageStatus = dao.lockPackageStatus(packageId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy gói OTA."));
            if (!"RELEASED".equals(packageStatus)) {
                throw AppException.conflict("Chỉ gói RELEASED mới được triển khai.");
            }
            Map<String, Object> packageInfo = packageDetails(packageId);
            Map<String, Object> gateway = dao.gateway(gatewayCode)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy gateway."));
            String firmware = String.valueOf(gateway.get("firmware_version"));
            String hardware = String.valueOf(gateway.get("hardware_model"));
            if (nodeId != null) {
                Map<String, Object> node = dao.node(nodeId, (UUID) gateway.get("gateway_id"))
                        .orElseThrow(() -> AppException.badRequest("Node không thuộc gateway đã chọn."));
                firmware = String.valueOf(node.get("firmware_version"));
                hardware = String.valueOf(node.get("hardware_model"));
            }
            @SuppressWarnings("unchecked")
            List<String> compatibleHardware = (List<String>) packageInfo.get("compatible_hardware");
            if (!isCompatible(hardware, compatibleHardware)) {
                throw AppException.conflict("Hardware của gateway/node không tương thích với gói OTA.");
            }
            String minimumFirmware = (String) packageInfo.get("min_firmware_version");
            if (minimumFirmware != null && compareVersions(firmware, minimumFirmware) < 0) {
                throw AppException.conflict("Firmware hiện tại thấp hơn mức tối thiểu của gói.");
            }
            if (dao.hasRunningDeployment(gatewayCode, nodeId)) {
                throw AppException.conflict("Thiết bị đang có đợt OTA chưa kết thúc; hãy chờ hoặc xử lý đợt đó trước.");
            }
            try {
                return dao.createDeployment(packageId, gatewayCode, nodeId, actorId)
                        .orElseThrow(() -> AppException.conflict("Gói không còn được phát hành để triển khai."));
            } catch (DuplicateKeyException exception) {
                throw AppException.conflict("Thiết bị đang có đợt OTA chưa kết thúc; hãy chờ hoặc xử lý đợt đó trước.");
            }
        });
    }

    public Map<String, Object> updateDeployment(UUID deploymentId, DeploymentUpdate request) {
        return transactions.execute(Tv6Actor.userId(), "tv6-ota-agent-update", () -> {
            dao.lockDeploymentStatus(deploymentId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy đợt triển khai OTA."));
            Map<String, Object> current = deploymentDetails(deploymentId);
            String oldStatus = String.valueOf(current.get("status"));
            String nextStatus = upper(request.status());
            if (!DEPLOYMENT_STATUSES.contains(nextStatus) || "ROLLBACK".equals(nextStatus)) {
                throw AppException.badRequest("Trạng thái chuyển tiếp OTA không hợp lệ.");
            }
            BigDecimal progress = request.progressPct() == null
                    ? (BigDecimal) current.get("progress_pct")
                    : request.progressPct();
            if (progress.compareTo(BigDecimal.ZERO) < 0 || progress.compareTo(MAX_PROGRESS) > 0) {
                throw AppException.badRequest("Tiến độ OTA phải nằm trong khoảng 0–100.");
            }
            if (progress.compareTo((BigDecimal) current.get("progress_pct")) < 0) {
                throw AppException.conflict("Tiến độ OTA không được giảm.");
            }
            if (!allowedTransition(oldStatus, nextStatus)) {
                throw AppException.conflict("Không thể chuyển OTA từ " + oldStatus + " sang " + nextStatus + ".");
            }
            if ("FAILED".equals(nextStatus) && (request.message() == null || request.message().isBlank())) {
                throw AppException.badRequest("Cần ghi lý do khi triển khai thất bại.");
            }
            Boolean integrityOk = request.integrityOk();
            if (request.sha256() != null && !request.sha256().isBlank()) {
                String reported = request.sha256().trim().toLowerCase(Locale.ROOT);
                if (!reported.matches("^[0-9a-f]{64}$")) {
                    throw AppException.badRequest("sha256 do gateway gửi phải gồm đúng 64 ký tự hex.");
                }
                boolean matches = reported.equals(String.valueOf(current.get("sha256")).trim().toLowerCase(Locale.ROOT));
                if (!matches && Boolean.TRUE.equals(integrityOk)) {
                    throw AppException.conflict("SHA-256 gateway tính được không khớp với gói OTA.");
                }
                integrityOk = matches;
            }
            if ("VERIFY".equals(nextStatus)
                    && (!Boolean.TRUE.equals(integrityOk) || !Boolean.TRUE.equals(request.compatibilityOk()))) {
                throw AppException.conflict("Chỉ chuyển VERIFY khi checksum và tương thích đều đạt.");
            }
            if ("ACTIVE".equals(nextStatus)) {
                if (!"VERIFY".equals(oldStatus)
                        || !Boolean.TRUE.equals(current.get("integrity_ok"))
                        || !Boolean.TRUE.equals(current.get("compatibility_ok"))) {
                    throw AppException.conflict("Chỉ kích hoạt sau VERIFY thành công.");
                }
                progress = MAX_PROGRESS;
            }
            DeploymentUpdate normalized = new DeploymentUpdate(nextStatus, progress,
                    integrityOk, request.compatibilityOk(), trimToNull(request.message()));
            if (dao.updateDeployment(deploymentId, normalized) == 0) {
                throw AppException.notFound("Không tìm thấy đợt triển khai OTA.");
            }
            return deploymentDetails(deploymentId);
        });
    }

    public Map<String, Object> rollback(UUID deploymentId, String reason, UUID actorId) {
        if (reason == null || reason.isBlank()) {
            throw AppException.badRequest("Cần ghi lý do rollback.");
        }
        return transactions.execute(actorId, "tv6-ota-rollback", () -> {
            dao.lockDeploymentStatus(deploymentId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy đợt triển khai OTA."));
            Map<String, Object> deployment = deploymentDetails(deploymentId);
            String status = String.valueOf(deployment.get("status"));
            if ("ROLLBACK".equals(status) && Boolean.FALSE.equals(deployment.get("rollback_success"))) {
                if (dao.setRollbackResult(deploymentId, null, reason.trim()) == 0) {
                    throw AppException.conflict("Không thể đưa rollback trở lại trạng thái chờ.");
                }
                return deploymentDetails(deploymentId);
            }
            if (!Set.of("ACTIVE", "FAILED").contains(status)) {
                throw AppException.conflict("Chỉ đợt ACTIVE hoặc FAILED mới có thể rollback.");
            }
            UUID previousPackageId = (UUID) deployment.get("previous_package_id");
            if (previousPackageId == null) {
                throw AppException.conflict("Không có gói trước đó để khôi phục.");
            }
            Map<String, Object> previousPackage = packageDetails(previousPackageId);
            DeploymentUpdate update = new DeploymentUpdate(
                    "ROLLBACK", (BigDecimal) deployment.get("progress_pct"),
                    (Boolean) deployment.get("integrity_ok"), (Boolean) deployment.get("compatibility_ok"),
                    reason.trim());
            if (dao.updateDeployment(deploymentId, update) == 0) {
                throw AppException.notFound("Không tìm thấy đợt triển khai OTA.");
            }
            if ("FIRMWARE".equals(deployment.get("package_type"))) {
                dao.restoreFirmware(String.valueOf(deployment.get("gateway_code")),
                        (UUID) deployment.get("node_id"), String.valueOf(previousPackage.get("version")));
            }
            if (dao.setRollbackResult(deploymentId, null, null) == 0) {
                throw AppException.conflict("Không thể ghi nhận trạng thái chờ rollback tại gateway.");
            }
            return deploymentDetails(deploymentId);
        });
    }

    public Map<String, Object> completeRollback(UUID deploymentId, boolean success, String message, UUID actorId) {
        if (message == null || message.isBlank()) {
            throw AppException.badRequest("Cần thông điệp kết quả rollback.");
        }
        return transactions.execute(actorId, "tv6-ota-rollback-result", () -> {
            dao.lockDeploymentStatus(deploymentId)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy đợt triển khai OTA."));
            Map<String, Object> deployment = deploymentDetails(deploymentId);
            if (!"ROLLBACK".equals(deployment.get("status"))) {
                throw AppException.conflict("Đợt triển khai không ở trạng thái ROLLBACK.");
            }
            if (deployment.get("rollback_success") != null) {
                throw AppException.conflict("Rollback đã được xác nhận trước đó.");
            }
            if (dao.setRollbackResult(deploymentId, success, success ? null : message.trim()) == 0) {
                throw AppException.conflict("Không tìm thấy rollback đang chờ xác nhận.");
            }
            return deploymentDetails(deploymentId);
        });
    }

    public Map<String, Object> nextForGateway(String gatewayCode) {
        if (dao.gateway(gatewayCode).isEmpty()) {
            throw AppException.notFound("Không tìm thấy gateway.");
        }
        return dao.nextPendingDeployment(gatewayCode).orElse(Map.of());
    }

    private boolean allowedTransition(String oldStatus, String newStatus) {
        if (oldStatus.equals(newStatus)) {
            return "DOWNLOADING".equals(oldStatus);
        }
        return switch (oldStatus) {
            case "PENDING" -> Set.of("DOWNLOADING", "FAILED").contains(newStatus);
            case "DOWNLOADING" -> Set.of("VERIFY", "FAILED").contains(newStatus);
            case "VERIFY" -> Set.of("ACTIVE", "FAILED").contains(newStatus);
            default -> false;
        };
    }

    private boolean isCompatible(String hardware, List<String> accepted) {
        if (hardware == null || accepted == null) {
            return false;
        }
        String actual = hardware.trim().toLowerCase(Locale.ROOT);
        return accepted.stream().filter(value -> value != null)
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .anyMatch(value -> actual.equals(value) || actual.startsWith(value + " +"));
    }

    private int compareVersions(String current, String minimum) {
        if (!validVersion(current)) {
            throw AppException.conflict("Phiên bản firmware hiện tại không hợp lệ.");
        }
        String[] left = current.split("\\.");
        String[] right = minimum.split("\\.");
        for (int index = 0; index < Math.max(left.length, right.length); index++) {
            int currentPart = index < left.length ? Integer.parseInt(left[index]) : 0;
            int minimumPart = index < right.length ? Integer.parseInt(right[index]) : 0;
            if (currentPart != minimumPart) {
                return Integer.compare(currentPart, minimumPart);
            }
        }
        return 0;
    }

    private boolean validVersion(String version) {
        return version != null && version.matches("^\\d+(\\.\\d+){0,3}$");
    }

    private String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
