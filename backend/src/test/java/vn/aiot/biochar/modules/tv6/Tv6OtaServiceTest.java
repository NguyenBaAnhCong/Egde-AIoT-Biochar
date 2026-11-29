package vn.aiot.biochar.modules.tv6;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.dao.DuplicateKeyException;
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

    @Test
    void refusesSecondDeploymentWhileTargetHasOneRunning() {
        Tv6OtaDao dao = releasedPackageOnCompatibleGateway();
        when(dao.hasRunningDeployment("GW01", null)).thenReturn(true);

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());

        AppException exception = assertThrows(
                AppException.class, () -> service.createDeployment(PACKAGE_ID, "GW01", null, null));

        assertEquals(409, exception.status());
        verify(dao, never()).createDeployment(PACKAGE_ID, "GW01", null, null);
    }

    @Test
    void reportsConflictWhenDatabaseBlocksConcurrentDeployment() {
        Tv6OtaDao dao = releasedPackageOnCompatibleGateway();
        when(dao.createDeployment(PACKAGE_ID, "GW01", null, null))
                .thenThrow(new DuplicateKeyException("ux_ota_one_running_per_target"));

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());

        AppException exception = assertThrows(
                AppException.class, () -> service.createDeployment(PACKAGE_ID, "GW01", null, null));

        assertEquals(409, exception.status());
    }

    @Test
    void refusesVerifyWhenReportedChecksumDiffersFromPackage() {
        UUID deploymentId = UUID.randomUUID();
        Tv6OtaDao dao = downloadingDeployment(deploymentId);

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());

        AppException exception = assertThrows(AppException.class, () -> service.updateDeployment(deploymentId,
                new DeploymentUpdate("VERIFY", new BigDecimal("95"), true, true, null, "b".repeat(64))));

        assertEquals(409, exception.status());
        verify(dao, never()).updateDeployment(eq(deploymentId), any());
    }

    @Test
    void verifyUsesServerSideChecksumComparison() {
        UUID deploymentId = UUID.randomUUID();
        Tv6OtaDao dao = downloadingDeployment(deploymentId);
        when(dao.updateDeployment(eq(deploymentId), any())).thenReturn(1);

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());
        service.updateDeployment(deploymentId,
                new DeploymentUpdate("VERIFY", new BigDecimal("95"), null, true, null, "A".repeat(64)));

        verify(dao).updateDeployment(deploymentId,
                new DeploymentUpdate("VERIFY", new BigDecimal("95"), true, true, null));
    }

    @Test
    void failedReportWithWrongChecksumRecordsIntegrityFailure() {
        UUID deploymentId = UUID.randomUUID();
        Tv6OtaDao dao = downloadingDeployment(deploymentId);
        when(dao.updateDeployment(eq(deploymentId), any())).thenReturn(1);

        Tv6OtaService service = new Tv6OtaService(dao, new ImmediateTransactions());
        service.updateDeployment(deploymentId,
                new DeploymentUpdate("FAILED", new BigDecimal("80"), null, true, "SHA-256 artifact không khớp.",
                        "c".repeat(64)));

        verify(dao).updateDeployment(deploymentId,
                new DeploymentUpdate("FAILED", new BigDecimal("80"), false, true, "SHA-256 artifact không khớp."));
    }

    private static final UUID PACKAGE_ID = UUID.randomUUID();

    private static Tv6OtaDao releasedPackageOnCompatibleGateway() {
        Tv6OtaDao dao = mock(Tv6OtaDao.class);
        when(dao.lockPackageStatus(PACKAGE_ID)).thenReturn(Optional.of("RELEASED"));
        when(dao.packageById(PACKAGE_ID)).thenReturn(Optional.of(Map.of(
                "compatible_hardware", List.of("Raspberry Pi 5"))));
        when(dao.gateway("GW01")).thenReturn(Optional.of(Map.of(
                "gateway_id", UUID.randomUUID(),
                "hardware_model", "Raspberry Pi 5 + RAK2287",
                "firmware_version", "1.0.0")));
        return dao;
    }

    private static Tv6OtaDao downloadingDeployment(UUID deploymentId) {
        Tv6OtaDao dao = mock(Tv6OtaDao.class);
        when(dao.lockDeploymentStatus(deploymentId)).thenReturn(Optional.of("DOWNLOADING"));
        when(dao.deployment(deploymentId)).thenReturn(Optional.of(new HashMap<>(Map.of(
                "status", "DOWNLOADING",
                "progress_pct", new BigDecimal("80"),
                "sha256", "a".repeat(64)))));
        when(dao.deploymentEvents(deploymentId)).thenReturn(List.of());
        return dao;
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
