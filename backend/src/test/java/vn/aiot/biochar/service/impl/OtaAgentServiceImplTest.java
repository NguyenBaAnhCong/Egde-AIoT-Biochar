package vn.aiot.biochar.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.IEdgeDeviceDao;
import vn.aiot.biochar.dao.IOtaDeploymentDao;
import vn.aiot.biochar.dto.request.DeploymentProgressRequest;
import vn.aiot.biochar.service.IOtaDeploymentService;
import vn.aiot.biochar.wrapper.DeploymentProgress;

class OtaAgentServiceImplTest {

    private final IOtaDeploymentDao deploymentDao = mock(IOtaDeploymentDao.class);
    private final Tv6Fixtures.ImmediateTransactions transactions = new Tv6Fixtures.ImmediateTransactions();
    private final OtaAgentServiceImpl service = new OtaAgentServiceImpl(deploymentDao, mock(IEdgeDeviceDao.class),
            mock(IOtaDeploymentService.class), transactions);

    private void current(UUID id, String status, String progress, Boolean integrityOk, Boolean compatibilityOk) {
        when(deploymentDao.lockStatus(id)).thenReturn(Optional.of(status));
        when(deploymentDao.findById(id)).thenReturn(Optional.of(
                Tv6Fixtures.deployment(id, status, progress, integrityOk, compatibilityOk)));
    }

    @Test
    void refusesActivationWhenChecksumWasNotVerified() {
        UUID id = UUID.randomUUID();
        current(id, "VERIFY", "95", false, true);

        AppException exception = assertThrows(AppException.class, () -> service.report(id,
                new DeploymentProgressRequest("ACTIVE", new BigDecimal("100"), true, true, null, null), null));

        assertEquals(409, exception.status());
        verify(deploymentDao, never()).updateProgress(eq(id), any());
    }

    @Test
    void refusesVerifyWhenReportedChecksumDiffersFromPackage() {
        UUID id = UUID.randomUUID();
        current(id, "DOWNLOADING", "80", null, null);

        AppException exception = assertThrows(AppException.class, () -> service.report(id,
                new DeploymentProgressRequest("VERIFY", new BigDecimal("95"), true, true, null, "b".repeat(64)),
                null));

        assertEquals(409, exception.status());
        verify(deploymentDao, never()).updateProgress(eq(id), any());
    }

    @Test
    void verifyUsesServerSideChecksumComparison() {
        UUID id = UUID.randomUUID();
        current(id, "DOWNLOADING", "80", null, null);
        when(deploymentDao.updateProgress(eq(id), any())).thenReturn(1);

        service.report(id, new DeploymentProgressRequest("VERIFY", new BigDecimal("95"), null, true, null,
                "A".repeat(64)), null);

        verify(deploymentDao).updateProgress(id,
                new DeploymentProgress("VERIFY", new BigDecimal("95"), true, true, null));
    }

    @Test
    void failedReportWithWrongChecksumRecordsIntegrityFailure() {
        UUID id = UUID.randomUUID();
        current(id, "DOWNLOADING", "80", null, null);
        when(deploymentDao.updateProgress(eq(id), any())).thenReturn(1);

        service.report(id, new DeploymentProgressRequest("FAILED", new BigDecimal("80"), null, true,
                "SHA-256 artifact không khớp.", "c".repeat(64)), null);

        verify(deploymentDao).updateProgress(id,
                new DeploymentProgress("FAILED", new BigDecimal("80"), false, true, "SHA-256 artifact không khớp."));
    }

    @Test
    void progressMayNotGoBackwards() {
        UUID id = UUID.randomUUID();
        current(id, "DOWNLOADING", "60", null, null);

        assertEquals(409, assertThrows(AppException.class, () -> service.report(id,
                new DeploymentProgressRequest("DOWNLOADING", new BigDecimal("40"), null, null, null, null),
                null)).status());
    }

    @Test
    void activationAfterVerifyForcesFullProgress() {
        UUID id = UUID.randomUUID();
        UUID apiKeyId = UUID.randomUUID();
        current(id, "VERIFY", "95", true, true);
        when(deploymentDao.updateProgress(eq(id), any())).thenReturn(1);

        service.report(id, new DeploymentProgressRequest("active", null, null, null, null, null), apiKeyId);

        verify(deploymentDao).updateProgress(id,
                new DeploymentProgress("ACTIVE", new BigDecimal("100"), null, null, null));
        assertEquals(apiKeyId, transactions.gatewayActorId());
        assertEquals("tv6-ota-agent-update", transactions.gatewayReason());
    }
}
