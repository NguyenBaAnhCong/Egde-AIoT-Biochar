package vn.aiot.biochar.modules.devices;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.DeviceDao;

@Service
public class DeviceService {

    private final DeviceDao deviceDao;
    private final UserTransactionService transactions;

    public DeviceService(DeviceDao deviceDao, UserTransactionService transactions) {
        this.deviceDao = deviceDao;
        this.transactions = transactions;
    }

    public List<Map<String, Object>> listDevices() {
        return deviceDao.listDevices();
    }

    public List<Map<String, Object>> listReadings(
            UUID nodeId, UUID sensorId, UUID plotId, java.time.OffsetDateTime from,
            java.time.OffsetDateTime to, int limit) {
        if (limit < 1 || limit > 500) {
            throw AppException.badRequest("limit phải nằm trong khoảng 1 đến 500");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw AppException.badRequest("Thời gian bắt đầu phải trước thời gian kết thúc");
        }
        return deviceDao.listReadings(nodeId, sensorId, plotId, from, to, limit);
    }

    public List<Map<String, Object>> listConfigs(UUID nodeId) {
        if (!deviceDao.nodeExists(nodeId)) {
            throw AppException.notFound("Không tìm thấy node");
        }
        return deviceDao.listConfigs(nodeId);
    }

    public Map<String, Object> createConfig(UUID actorId, UUID nodeId, ConfigRequest request) {
        if (!deviceDao.nodeExists(nodeId)) {
            throw AppException.notFound("Không tìm thấy node");
        }
        if (request.sensorId() != null) {
            if (!deviceDao.sensorBelongsToNode(request.sensorId(), nodeId)) {
                throw AppException.notFound("Cảm biến không tồn tại hoặc không thuộc node này");
            }
        }
        if (deviceDao.configExists(nodeId, request.configVersion())) {
            throw AppException.conflict("Phiên bản cấu hình này đã tồn tại cho node");
        }

        return transactions.execute(actorId, "Tạo cấu hình cảm biến",
                () -> deviceDao.createConfig(actorId, nodeId, request.sensorId(),
                    request.configVersion(), request.samplingIntervalSeconds(),
                    request.loraSpreadingFactor(), request.txPowerDbm(), request.edgeThresholds()));
    }

    public record ConfigRequest(
            UUID sensorId,
            int configVersion,
            int samplingIntervalSeconds,
            Integer loraSpreadingFactor,
            Integer txPowerDbm,
            Map<String, Object> edgeThresholds) {
    }
}
