package vn.aiot.biochar.service.impl;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.entity.EdgeDevice;
import vn.aiot.biochar.entity.ModelVersion;
import vn.aiot.biochar.entity.OtaDeployment;
import vn.aiot.biochar.entity.OtaPackage;

/** Dữ liệu mẫu dùng chung cho test service TV6. */
final class Tv6Fixtures {

    private Tv6Fixtures() {
    }

    static ModelVersion version(UUID id, String status, String taskType) {
        return new ModelVersion(id, UUID.randomUUID(), "SOIL-AD", taskType, "1.0.0", null, "TFLITE", "INT8",
                "s3://models/a.tflite", "a".repeat(64), null, null, null, null, null, null, status,
                null, null, null, null, null, null, null, null, null, null);
    }

    static OtaPackage otaPackage(UUID id, String type, String status, List<String> hardware, String minFirmware) {
        return new OtaPackage(id, "PKG-1", type, null, null, null, null, null, "2.0.0", "s3://ota/pkg.bin",
                "a".repeat(64), null, 1024L, hardware, minFirmware, null, status, null, null);
    }

    static EdgeDevice gateway(String hardware, String firmware) {
        return new EdgeDevice(UUID.randomUUID(), "GW01", null, null, hardware, firmware, null, "ONLINE");
    }

    static OtaDeployment deployment(UUID id, String status, String progress, Boolean integrityOk,
                                    Boolean compatibilityOk) {
        return new OtaDeployment(id, UUID.randomUUID(), "PKG-1", "MODEL", "2.0.0", "s3://ota/pkg.bin",
                "a".repeat(64), 1024L, List.of("Raspberry Pi 5"), null, null, UUID.randomUUID(), "GW01",
                "Raspberry Pi 5", "1.0.0", null, null, null, null, null, 1, status, new BigDecimal(progress),
                integrityOk, compatibilityOk, null, null, null, null, null, null, null);
    }

    static final class ImmediateTransactions extends UserTransactionService {
        private UUID gatewayActorId;
        private String gatewayReason;

        ImmediateTransactions() {
            super(null, null);
        }

        @Override
        public <T> T execute(UUID userId, String reason, Supplier<T> operation) {
            return operation.get();
        }

        @Override
        public <T> T executeAsGateway(UUID apiKeyId, String reason, Supplier<T> operation) {
            gatewayActorId = apiKeyId;
            gatewayReason = reason;
            return operation.get();
        }

        UUID gatewayActorId() {
            return gatewayActorId;
        }

        String gatewayReason() {
            return gatewayReason;
        }
    }
}
