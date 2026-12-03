package vn.aiot.biochar.service.impl;

import static vn.aiot.biochar.common.util.Tv6Text.trimToNull;
import static vn.aiot.biochar.common.util.Tv6Text.upper;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.common.util.FirmwareCompatibility;
import vn.aiot.biochar.dao.IEdgeDeviceDao;
import vn.aiot.biochar.dao.IOtaDeploymentDao;
import vn.aiot.biochar.dao.IOtaPackageDao;
import vn.aiot.biochar.dto.request.OtaDeploymentRequest;
import vn.aiot.biochar.dto.response.OtaDeploymentCreatedDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDetailDto;
import vn.aiot.biochar.dto.response.OtaDeploymentDto;
import vn.aiot.biochar.entity.EdgeDevice;
import vn.aiot.biochar.entity.OtaDeployment;
import vn.aiot.biochar.entity.OtaPackage;
import vn.aiot.biochar.mapper.Tv6Mapper;
import vn.aiot.biochar.service.IOtaDeploymentService;
import vn.aiot.biochar.wrapper.DeploymentProgress;

@Service
public class OtaDeploymentServiceImpl implements IOtaDeploymentService {

    static final String DEPLOYMENT_NOT_FOUND = "Không tìm thấy đợt triển khai OTA.";
    private static final String PACKAGE_NOT_FOUND = "Không tìm thấy gói OTA.";
    private static final String DEVICE_BUSY =
            "Thiết bị đang có đợt OTA chưa kết thúc; hãy chờ hoặc xử lý đợt đó trước.";

    private final IOtaDeploymentDao deploymentDao;
    private final IOtaPackageDao packageDao;
    private final IEdgeDeviceDao deviceDao;
    private final UserTransactionService transactions;

    public OtaDeploymentServiceImpl(IOtaDeploymentDao deploymentDao, IOtaPackageDao packageDao,
                                    IEdgeDeviceDao deviceDao, UserTransactionService transactions) {
        this.deploymentDao = deploymentDao;
        this.packageDao = packageDao;
        this.deviceDao = deviceDao;
        this.transactions = transactions;
    }

    @Override
    public List<OtaDeploymentDto> getAll(String status, String gatewayCode) {
        String normalized = status == null || status.isBlank() ? null : upper(status);
        if (normalized != null && !Tv6Constants.DEPLOYMENT_STATUSES.contains(normalized)) {
            throw AppException.badRequest("Trạng thái triển khai OTA không hợp lệ.");
        }
        return deploymentDao.find(normalized, trimToNull(gatewayCode), Tv6Constants.DEPLOYMENT_LIST_LIMIT)
                .stream().map(Tv6Mapper::toDto).toList();
    }

    @Override
    public OtaDeploymentDetailDto getById(UUID deploymentId) {
        OtaDeployment deployment = deploymentDao.findById(deploymentId)
                .orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
        return Tv6Mapper.toDetailDto(deployment, deploymentDao.getEvents(deploymentId));
    }

    @Override
    public OtaDeploymentCreatedDto create(OtaDeploymentRequest request, UUID actorId) {
        UUID packageId = request.packageId();
        String gatewayCode = request.gatewayCode();
        UUID nodeId = request.nodeId();
        UUID deploymentId = transactions.execute(actorId, "tv6-create-ota-deployment", () -> {
            String packageStatus = packageDao.lockStatus(packageId)
                    .orElseThrow(() -> AppException.notFound(PACKAGE_NOT_FOUND));
            if (!"RELEASED".equals(packageStatus)) {
                throw AppException.conflict("Chỉ gói RELEASED mới được triển khai.");
            }
            OtaPackage otaPackage = packageDao.findById(packageId)
                    .orElseThrow(() -> AppException.notFound(PACKAGE_NOT_FOUND));
            EdgeDevice target = deviceDao.getGateway(gatewayCode)
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy gateway."));
            if (nodeId != null) {
                target = deviceDao.getNode(nodeId, target.gatewayId())
                        .orElseThrow(() -> AppException.badRequest("Node không thuộc gateway đã chọn."));
            }
            if (!FirmwareCompatibility.isCompatible(target.hardwareModel(), otaPackage.compatibleHardware())) {
                throw AppException.conflict("Hardware của gateway/node không tương thích với gói OTA.");
            }
            String minimumFirmware = otaPackage.minFirmwareVersion();
            if (minimumFirmware != null
                    && FirmwareCompatibility.compareVersions(target.firmwareVersion(), minimumFirmware) < 0) {
                throw AppException.conflict("Firmware hiện tại thấp hơn mức tối thiểu của gói.");
            }
            if (deploymentDao.hasRunningDeployment(gatewayCode, nodeId)) {
                throw AppException.conflict(DEVICE_BUSY);
            }
            try {
                return deploymentDao.createFor(packageId, gatewayCode, nodeId, actorId)
                        .orElseThrow(() -> AppException.conflict("Gói không còn được phát hành để triển khai."));
            } catch (DuplicateKeyException exception) {
                throw AppException.conflict(DEVICE_BUSY);
            }
        });
        return new OtaDeploymentCreatedDto(deploymentId);
    }

    @Override
    public OtaDeploymentDetailDto rollback(UUID deploymentId, String reason, UUID actorId) {
        if (reason == null || reason.isBlank()) {
            throw AppException.badRequest("Cần ghi lý do rollback.");
        }
        return transactions.execute(actorId, "tv6-ota-rollback", () -> {
            deploymentDao.lockStatus(deploymentId).orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
            OtaDeployment deployment = deploymentDao.findById(deploymentId)
                    .orElseThrow(() -> AppException.notFound(DEPLOYMENT_NOT_FOUND));
            String status = deployment.status();
            if ("ROLLBACK".equals(status) && Boolean.FALSE.equals(deployment.rollbackSuccess())) {
                if (deploymentDao.setRollbackResult(deploymentId, null, reason.trim()) == 0) {
                    throw AppException.conflict("Không thể đưa rollback trở lại trạng thái chờ.");
                }
                return getById(deploymentId);
            }
            if (!Tv6Constants.ROLLBACKABLE_STATUSES.contains(status)) {
                throw AppException.conflict("Chỉ đợt ACTIVE hoặc FAILED mới có thể rollback.");
            }
            if (deployment.previousPackageId() == null) {
                throw AppException.conflict("Không có gói trước đó để khôi phục.");
            }
            OtaPackage previousPackage = packageDao.findById(deployment.previousPackageId())
                    .orElseThrow(() -> AppException.notFound(PACKAGE_NOT_FOUND));
            DeploymentProgress progress = new DeploymentProgress("ROLLBACK", deployment.progressPct(),
                    deployment.integrityOk(), deployment.compatibilityOk(), reason.trim());
            if (deploymentDao.updateProgress(deploymentId, progress) == 0) {
                throw AppException.notFound(DEPLOYMENT_NOT_FOUND);
            }
            if ("FIRMWARE".equals(deployment.packageType())) {
                deviceDao.restoreFirmware(deployment.gatewayCode(), deployment.nodeId(), previousPackage.version());
            }
            if (deploymentDao.setRollbackResult(deploymentId, null, null) == 0) {
                throw AppException.conflict("Không thể ghi nhận trạng thái chờ rollback tại gateway.");
            }
            return getById(deploymentId);
        });
    }
}
