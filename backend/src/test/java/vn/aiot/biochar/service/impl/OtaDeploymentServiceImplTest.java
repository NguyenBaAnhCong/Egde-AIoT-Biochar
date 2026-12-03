package vn.aiot.biochar.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.IEdgeDeviceDao;
import vn.aiot.biochar.dao.IOtaDeploymentDao;
import vn.aiot.biochar.dao.IOtaPackageDao;
import vn.aiot.biochar.dto.request.OtaDeploymentRequest;

class OtaDeploymentServiceImplTest {

    private static final UUID PACKAGE_ID = UUID.randomUUID();
    private static final OtaDeploymentRequest REQUEST = new OtaDeploymentRequest(PACKAGE_ID, "GW01", null);

    private final IOtaDeploymentDao deploymentDao = mock(IOtaDeploymentDao.class);
    private final IOtaPackageDao packageDao = mock(IOtaPackageDao.class);
    private final IEdgeDeviceDao deviceDao = mock(IEdgeDeviceDao.class);
    private final OtaDeploymentServiceImpl service = new OtaDeploymentServiceImpl(
            deploymentDao, packageDao, deviceDao, new Tv6Fixtures.ImmediateTransactions());

    private void releasedPackage(List<String> hardware, String minFirmware, String gatewayHardware,
                                 String gatewayFirmware) {
        when(packageDao.lockStatus(PACKAGE_ID)).thenReturn(Optional.of("RELEASED"));
        when(packageDao.findById(PACKAGE_ID)).thenReturn(Optional.of(
                Tv6Fixtures.otaPackage(PACKAGE_ID, "MODEL", "RELEASED", hardware, minFirmware)));
        when(deviceDao.getGateway("GW01")).thenReturn(Optional.of(
                Tv6Fixtures.gateway(gatewayHardware, gatewayFirmware)));
    }

    @Test
    void createsDeploymentForCompatibleHardwareAndFirmware() {
        UUID deploymentId = UUID.randomUUID();
        releasedPackage(List.of("Raspberry Pi 5"), "1.2.0", "Raspberry Pi 5 + RAK2287", "1.10.0");
        when(deploymentDao.createFor(PACKAGE_ID, "GW01", null, null)).thenReturn(Optional.of(deploymentId));

        assertEquals(deploymentId, service.create(REQUEST, null).deploymentId());
        verify(deploymentDao).createFor(PACKAGE_ID, "GW01", null, null);
    }

    @Test
    void rejectsDeploymentWhenHardwareDoesNotMatch() {
        releasedPackage(List.of("Raspberry Pi 5"), null, "ESP32", "1.2.0");

        assertEquals(409, assertThrows(AppException.class, () -> service.create(REQUEST, null)).status());
        verify(deploymentDao, never()).createFor(PACKAGE_ID, "GW01", null, null);
    }

    @Test
    void rejectsDeploymentWhenFirmwareIsTooOld() {
        releasedPackage(List.of("Raspberry Pi 5"), "1.10.0", "Raspberry Pi 5", "1.9.9");

        assertEquals(409, assertThrows(AppException.class, () -> service.create(REQUEST, null)).status());
    }

    @Test
    void refusesSecondDeploymentWhileTargetHasOneRunning() {
        releasedPackage(List.of("Raspberry Pi 5"), null, "Raspberry Pi 5 + RAK2287", "1.0.0");
        when(deploymentDao.hasRunningDeployment("GW01", null)).thenReturn(true);

        assertEquals(409, assertThrows(AppException.class, () -> service.create(REQUEST, null)).status());
        verify(deploymentDao, never()).createFor(PACKAGE_ID, "GW01", null, null);
    }

    @Test
    void reportsConflictWhenDatabaseBlocksConcurrentDeployment() {
        releasedPackage(List.of("Raspberry Pi 5"), null, "Raspberry Pi 5 + RAK2287", "1.0.0");
        when(deploymentDao.createFor(PACKAGE_ID, "GW01", null, null))
                .thenThrow(new DuplicateKeyException("ux_ota_one_running_per_target"));

        assertEquals(409, assertThrows(AppException.class, () -> service.create(REQUEST, null)).status());
    }

    @Test
    void rollbackNeedsPreviousPackage() {
        UUID deploymentId = UUID.randomUUID();
        when(deploymentDao.lockStatus(deploymentId)).thenReturn(Optional.of("ACTIVE"));
        when(deploymentDao.findById(deploymentId)).thenReturn(Optional.of(
                Tv6Fixtures.deployment(deploymentId, "ACTIVE", "100", true, true)));

        assertEquals(409, assertThrows(AppException.class,
                () -> service.rollback(deploymentId, "Mô hình mới báo động giả", null)).status());
    }
}
