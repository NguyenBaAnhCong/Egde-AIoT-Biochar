package vn.aiot.biochar.modules.calibration;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.CalibrationDao;

@Service
public class CalibrationService {

    private final CalibrationDao calibrationDao;
    private final UserTransactionService transactions;

    public CalibrationService(CalibrationDao calibrationDao, UserTransactionService transactions) {
        this.calibrationDao = calibrationDao;
        this.transactions = transactions;
    }

    public Map<String, Object> createSession(UUID actorId, SessionRequest request) {
        return transactions.execute(actorId, "Tạo phiên hiệu chuẩn", () -> {
            if (!calibrationDao.sensorExists(request.sensorId())) {
                throw AppException.notFound("Không tìm thấy cảm biến");
            }
            return calibrationDao.createSession(request.sensorId(), request.referenceDeviceId(),
                    request.sessionType(), request.performedAt(), actorId,
                    request.ambientTemperatureC(), request.notes());
        });
    }

    public Map<String, Object> createPoint(UUID actorId, UUID sessionId, PointRequest request) {
        return transactions.execute(actorId, "Thêm điểm đo hiệu chuẩn", () -> {
            if (!calibrationDao.sessionExists(sessionId)) {
                throw AppException.notFound("Không tìm thấy phiên hiệu chuẩn");
            }
            return calibrationDao.createPoint(sessionId, request.parameterCode(),
                    request.referenceValue(), request.sensorValue(),
                    request.replicateNumber(), request.measuredAt());
        });
    }

    public ComputeResponse compute(UUID actorId, UUID sessionId) {
        return transactions.execute(actorId, "Tính kết quả hiệu chuẩn", () -> {
            if (!calibrationDao.sessionExists(sessionId)) {
                throw AppException.notFound("Không tìm thấy phiên hiệu chuẩn");
            }
            if (!calibrationDao.hasEligiblePointGroups(sessionId)) {
                throw AppException.badRequest("Cần ít nhất hai điểm đo cho cùng một chỉ tiêu trước khi tính");
            }

            calibrationDao.computeResults(sessionId);
            List<Map<String, Object>> results = listResults(sessionId);
            return new ComputeResponse(sessionId, results.size(), results);
        });
    }

    public ResultsResponse results(UUID sessionId) {
        if (!calibrationDao.sessionExists(sessionId)) {
            throw AppException.notFound("Không tìm thấy phiên hiệu chuẩn");
        }
        List<Map<String, Object>> results = listResults(sessionId);
        return new ResultsResponse(sessionId, results.size(), results);
    }

    public SessionList sessions(UUID sensorId, int limit) {
        if (limit < 1 || limit > 100) {
            throw AppException.badRequest("limit phải nằm trong khoảng 1 đến 100");
        }
        List<Map<String, Object>> sessions = calibrationDao.listSessions(sensorId, limit);
        return new SessionList(sessions.size(), sessions);
    }

    private List<Map<String, Object>> listResults(UUID sessionId) {
        return calibrationDao.listResults(sessionId);
    }

    public record SessionRequest(
            UUID sensorId,
            UUID referenceDeviceId,
            String sessionType,
            OffsetDateTime performedAt,
            BigDecimal ambientTemperatureC,
            String notes) {
    }

    public record PointRequest(
            String parameterCode,
            BigDecimal referenceValue,
            BigDecimal sensorValue,
            short replicateNumber,
            OffsetDateTime measuredAt) {
    }

    public record SessionList(int count, List<Map<String, Object>> sessions) {
    }

    public record ComputeResponse(UUID session_id, int result_count, List<Map<String, Object>> results) {
    }

    public record ResultsResponse(UUID session_id, int count, List<Map<String, Object>> results) {
    }
}
