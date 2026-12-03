package vn.aiot.biochar.service.impl;

import static vn.aiot.biochar.common.util.Tv6Text.upper;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.constant.Tv6Constants;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.common.util.FirmwareCompatibility;
import vn.aiot.biochar.dao.IModelVersionDao;
import vn.aiot.biochar.dao.IOtaPackageDao;
import vn.aiot.biochar.dto.request.OtaPackageRequest;
import vn.aiot.biochar.dto.response.OtaKpiDto;
import vn.aiot.biochar.dto.response.OtaPackageCreatedDto;
import vn.aiot.biochar.dto.response.OtaPackageDetailDto;
import vn.aiot.biochar.dto.response.OtaPackageDto;
import vn.aiot.biochar.dto.response.StatusDto;
import vn.aiot.biochar.entity.ModelVersion;
import vn.aiot.biochar.entity.OtaPackage;
import vn.aiot.biochar.mapper.Tv6Mapper;
import vn.aiot.biochar.service.IOtaPackageService;

@Service
public class OtaPackageServiceImpl implements IOtaPackageService {

    private static final String PACKAGE_NOT_FOUND = "Không tìm thấy gói OTA.";

    private final IOtaPackageDao packageDao;
    private final IModelVersionDao versionDao;
    private final UserTransactionService transactions;

    public OtaPackageServiceImpl(IOtaPackageDao packageDao, IModelVersionDao versionDao,
                                 UserTransactionService transactions) {
        this.packageDao = packageDao;
        this.versionDao = versionDao;
        this.transactions = transactions;
    }

    @Override
    public List<OtaPackageDto> getAll() {
        return packageDao.getAll().stream().map(Tv6Mapper::toDto).toList();
    }

    @Override
    public List<OtaKpiDto> getKpis() {
        return packageDao.getKpis().stream().map(Tv6Mapper::toDto).toList();
    }

    @Override
    public OtaPackageDetailDto getById(UUID packageId) {
        return Tv6Mapper.toDetailDto(find(packageId));
    }

    private OtaPackage find(UUID packageId) {
        return packageDao.findById(packageId).orElseThrow(() -> AppException.notFound(PACKAGE_NOT_FOUND));
    }

    @Override
    public OtaPackageCreatedDto create(OtaPackageRequest request, UUID actorId) {
        String packageType = upper(request.packageType());
        if (!Tv6Constants.PACKAGE_TYPES.contains(packageType)) {
            throw AppException.badRequest("Loại gói OTA không hợp lệ.");
        }
        if (request.sha256() == null || !request.sha256().matches(Tv6Constants.SHA256_PATTERN)) {
            throw AppException.badRequest("SHA-256 phải gồm đúng 64 ký tự hex.");
        }
        if (request.sizeBytes() <= 0) {
            throw AppException.badRequest("Kích thước gói phải lớn hơn 0.");
        }
        List<String> hardware = request.compatibleHardware();
        if (hardware == null || hardware.isEmpty() || hardware.size() > Tv6Constants.MAX_HARDWARE_ITEMS
                || hardware.stream().anyMatch(value -> value == null || value.isBlank())) {
            throw AppException.badRequest("Hãy chỉ định từ 1 đến 20 hardware tương thích.");
        }
        if ("MODEL".equals(packageType)) {
            if (request.modelVersionId() == null) {
                throw AppException.badRequest("Gói MODEL phải liên kết với model version.");
            }
            ModelVersion version = versionDao.findById(request.modelVersionId())
                    .orElseThrow(() -> AppException.notFound("Không tìm thấy model version."));
            if (!Tv6Constants.USABLE_VERSION_STATUSES.contains(version.status())) {
                throw AppException.conflict("Chỉ model version đã APPROVED hoặc DEPLOYED mới được đóng gói.");
            }
        } else if (request.modelVersionId() != null) {
            throw AppException.badRequest("Chỉ gói MODEL mới được liên kết với model version.");
        }
        if (request.minFirmwareVersion() != null && !FirmwareCompatibility.validVersion(request.minFirmwareVersion())) {
            throw AppException.badRequest("min_firmware_version phải theo dạng số như 1.0.0.");
        }
        OtaPackage otaPackage = Tv6Mapper.toEntity(request, actorId);
        try {
            OtaPackage created = transactions.execute(actorId, "tv6-create-ota-package",
                    () -> packageDao.create(otaPackage));
            return new OtaPackageCreatedDto(created.packageId());
        } catch (DuplicateKeyException exception) {
            throw AppException.conflict("Mã gói OTA đã tồn tại.");
        }
    }

    @Override
    public StatusDto release(UUID packageId, UUID actorId) {
        transactions.execute(actorId, "tv6-release-ota-package", () -> {
            packageDao.lockStatus(packageId).orElseThrow(() -> AppException.notFound(PACKAGE_NOT_FOUND));
            OtaPackage otaPackage = find(packageId);
            if (!"DRAFT".equals(otaPackage.status())) {
                throw AppException.conflict("Chỉ gói DRAFT mới được phát hành.");
            }
            if (otaPackage.compatibleHardware() == null || otaPackage.compatibleHardware().isEmpty()) {
                throw AppException.conflict("Gói cần khai báo hardware tương thích trước khi phát hành.");
            }
            if ("MODEL".equals(otaPackage.packageType())
                    && !Tv6Constants.USABLE_VERSION_STATUSES.contains(otaPackage.modelVersionStatus())) {
                throw AppException.conflict("Model version chưa được duyệt để phát hành OTA.");
            }
            if (packageDao.updateStatus(packageId, "DRAFT", "RELEASED") == 0) {
                throw AppException.conflict("Trạng thái gói đã thay đổi.");
            }
            return null;
        });
        return new StatusDto("RELEASED");
    }

    @Override
    public StatusDto revoke(UUID packageId, UUID actorId) {
        transactions.execute(actorId, "tv6-revoke-ota-package", () -> {
            packageDao.lockStatus(packageId).orElseThrow(() -> AppException.notFound(PACKAGE_NOT_FOUND));
            OtaPackage otaPackage = find(packageId);
            if (!"RELEASED".equals(otaPackage.status())) {
                throw AppException.conflict("Chỉ gói RELEASED mới được thu hồi.");
            }
            if (packageDao.countRunningOrActiveDeployments(packageId) > 0) {
                throw AppException.conflict("Không thể thu hồi gói đang được triển khai hoặc đã kích hoạt.");
            }
            if (packageDao.updateStatus(packageId, "RELEASED", "REVOKED") == 0) {
                throw AppException.conflict("Trạng thái gói đã thay đổi.");
            }
            return null;
        });
        return new StatusDto("REVOKED");
    }
}
