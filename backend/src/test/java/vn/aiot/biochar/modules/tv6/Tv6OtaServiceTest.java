package vn.aiot.biochar.modules.tv6;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.Tv6OtaDao;
import vn.aiot.biochar.dao.Tv6OtaDao.DeploymentUpdate;

class Tv6OtaServiceTest {

    @Test
    void createsDeploymentForCompatibleHardwareAndFirmware() {
        Tv6OtaDao dao = mock(Tv6OtaDao.class);
        UUID packageId = UUID.randomUUID();
        UUID gatewayId = UUID.randomUUID();
        UUID deploymentId = UUID.randomUUID();
        when(dao.lockPackageStatus(packageId)).thenReturn(Optional.of("RELEASED"));
        when(dao.packageById(packageId)).thenReturn(Optional.of(Map.of(
                "compatible_hardware", List.of("Raspberry Pi 5"),
                "min_firmware_version", "1.2.0")));
        when(dao.gateway("GW01")).thenReturn(Optional.of(Map.of(
                "gateway_id", gatewayId,
                "hardware_model", "Raspberry Pi 5 + RAK2287",
                "firmware_version", "1.10.0")));
        when(dao.createDeployment(packageId, "GW01", null, null)).thenReturn(Optional.of(deploymentId));

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());

        assertEquals(deploymentId, service.createDeployment(packageId, "GW01", null, null));
        verify(dao).createDeployment(packageId, "GW01", null, null);
    }

    @Test
    void rejectsDeploymentWhenHardwareDoesNotMatch() {
        Tv6OtaDao dao = mock(Tv6OtaDao.class);
        UUID packageId = UUID.randomUUID();
        when(dao.lockPackageStatus(packageId)).thenReturn(Optional.of("RELEASED"));
        when(dao.packageById(packageId)).thenReturn(Optional.of(Map.of(
                "compatible_hardware", List.of("Raspberry Pi 5"))));
        when(dao.gateway("GW01")).thenReturn(Optional.of(Map.of(
                "gateway_id", UUID.randomUUID(),
                "hardware_model", "ESP32",
                "firmware_version", "1.2.0")));

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());

        AppException exception = assertThrows(
                AppException.class, () -> service.createDeployment(packageId, "GW01", null, null));

        assertEquals(409, exception.status());
        verify(dao, never()).createDeployment(packageId, "GW01", null, null);
    }

    @Test
    void refusesActivationWhenChecksumWasNotVerified() {
        Tv6OtaDao dao = mock(Tv6OtaDao.class);
        UUID deploymentId = UUID.randomUUID();
        when(dao.lockDeploymentStatus(deploymentId)).thenReturn(Optional.of("VERIFY"));
        when(dao.deployment(deploymentId)).thenReturn(Optional.of(new HashMap<>(Map.of(
                "status", "VERIFY",
                "progress_pct", new BigDecimal("95"),
                "integrity_ok", false,
                "compatibility_ok", true))));
        when(dao.deploymentEvents(deploymentId)).thenReturn(List.of());

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());

        AppException exception = assertThrows(AppException.class, () -> service.updateDeployment(
                deploymentId, new DeploymentUpdate("ACTIVE", new BigDecimal("100"), true, true, null)));

        assertEquals(409, exception.status());
        verify(dao, never()).updateDeployment(deploymentId,
                new DeploymentUpdate("ACTIVE", new BigDecimal("100"), true, true, null));
    }

    private static class ImmediateTransactions extends UserTransactionService {
        ImmediateTransactions() {
            super(null, null);
        }

        @Override
        public <T> T execute(UUID userId, String reason, Supplier<T> operation) {
            return operation.get();
        }
    }
}
