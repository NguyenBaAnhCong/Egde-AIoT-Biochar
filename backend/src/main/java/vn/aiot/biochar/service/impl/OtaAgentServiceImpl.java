package vn.aiot.biochar.service.impl;

import static vn.aiot.biochar.common.util.Tv6Text.trimToNull;
import static vn.aiot.biochar.common.util.Tv6Text.upper;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.IEdgeDeviceDao;
import vn.aiot.biochar.dao.IOtaDeploymentDao;
import vn.aiot.biochar.dto.request.DeploymentProgressRequest;
import vn.aiot.biochar.dto.request.RollbackResultRequest;
import vn.aiot.biochar.dto.response.OtaAgentTaskDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.entity.OtaDeployment;
import vn.aiot.biochar.mapper.Tv6Mapper;
import vn.aiot.biochar.service.IOtaAgentService;
import vn.aiot.biochar.service.IOtaDeploymentService;
import vn.aiot.biochar.wrapper.DeploymentProgress;

@Service
public class OtaAgentServiceImpl implements IOtaAgentService {

    private static final String DEPLOYMENT_NOT_FOUND = OtaDeploymentServiceImpl.DEPLOYMENT_NOT_FOUND;

    private final IOtaDeploymentDao deploymentDao;
    private final IEdgeDeviceDao deviceDao;
    private final IOtaDeploymentService deploymentService;
    private final UserTransactionService transactions;

    public OtaAgentServiceImpl(IOtaDeploymentDao deploymentDao, IEdgeDeviceDao deviceDao,
                               IOtaDeploymentService deploymentService, UserTransactionService transactions) {
        this.deploymentDao = deploymentDao;
        this.deviceDao = deviceDao;
        this.deploymentService = deploymentService;
        this.transactions = transactions;
    }

    @Override
    public Optional<OtaAgentTaskDto> next(String gatewayCode) {
        if (deviceDao.getGateway(gatewayCode).isEmpty()) {
            throw AppException.notFound("Không tìm thấy gateway.");
        }
        return deploymentDao.nextPending(gatewayCode).map(Tv6Mapper::toDto);
    }

    @Override
    public OtaDeploymentDetailDto report(UUID deploymentId, DeploymentProgressRequest request, UUID apiKeyId) {
        DeploymentProgress reported = Tv6Mapper.toProgress(request);
        return transactions.executeAsGateway(apiKeyId, "tv6-ota-agent-update", () -> {
            deploymentDao.lockStatus(deploymentId).orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
            OtaDeployment current = deploymentDao.findById(deploymentId)
                    .orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
            DeploymentProgress normalized = validateProgress(current, reported);
            if (deploymentDao.updateProgress(deploymentId, normalized) == 0) {
                throw AppException.notFound(DEPLOYMENT_NOT_FOUND);
            }
            return deploymentService.getById(deploymentId);
        });
    }

    /** Kiểm tra chuyển trạng thái, tiến độ và checksum; trả về bản cập nhật đã chuẩn hoá. */
    DeploymentProgress validateProgress(OtaDeployment current, DeploymentProgress request) {
        String oldStatus = current.status();
        String nextStatus = upper(request.status());
        if (!Tv6Constants.DEPLOYMENT_STATUSES.contains(nextStatus) || "ROLLBACK".equals(nextStatus)) {
            throw AppException.badRequest("Trạng thái chuyển tiếp OTA không hợp lệ.");
        }
        BigDecimal progress = request.progressPct() == null ? current.progressPct() : request.progressPct();
        if (progress.compareTo(BigDecimal.ZERO) < 0 || progress.compareTo(Tv6Constants.MAX_PROGRESS) > 0) {
            throw AppException.badRequest("Tiến độ OTA phải nằm trong khoảng 0–100.");
        }
        if (progress.compareTo(current.progressPct()) < 0) {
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
            String reportedHash = request.sha256().trim().toLowerCase(Locale.ROOT);
            if (!reportedHash.matches("^[0-9a-f]{64}$")) {
                throw AppException.badRequest("sha256 do gateway gửi phải gồm đúng 64 ký tự hex.");
            }
            String expected = current.sha256() == null ? "" : current.sha256().trim().toLowerCase(Locale.ROOT);
            boolean matches = reportedHash.equals(expected);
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
            if (!"VERIFY".equals(oldStatus) || !Boolean.TRUE.equals(current.integrityOk())
                    || !Boolean.TRUE.equals(current.compatibilityOk())) {
                throw AppException.conflict("Chỉ kích hoạt sau VERIFY thành công.");
            }
            progress = Tv6Constants.MAX_PROGRESS;
        }
        return new DeploymentProgress(nextStatus, progress, integrityOk, request.compatibilityOk(),
                trimToNull(request.message()));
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

    @Override
    public OtaDeploymentDetailDto completeRollback(
            UUID deploymentId, RollbackResultRequest request, UUID apiKeyId) {
        String message = request.message();
        if (message == null || message.isBlank()) {
            throw AppException.badRequest("Cần thông điệp kết quả rollback.");
        }
        boolean success = Boolean.TRUE.equals(request.success());
        return transactions.executeAsGateway(apiKeyId, "tv6-ota-rollback-result", () -> {
            deploymentDao.lockStatus(deploymentId).orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
            OtaDeployment deployment = deploymentDao.findById(deploymentId)
                    .orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
            if (!"ROLLBACK".equals(deployment.status())) {
                throw AppException.conflict("Đợt triển khai không ở trạng thái ROLLBACK.");
            }
            if (deployment.rollbackSuccess() != null) {
                throw AppException.conflict("Rollback đã được xác nhận trước đó.");
            }
            if (deploymentDao.setRollbackResult(deploymentId, success, success ? null : message.trim()) == 0) {
                throw AppException.conflict("Không tìm thấy rollback đang chờ xác nhận.");
            }
            return deploymentService.getById(deploymentId);
        });
    }
}
