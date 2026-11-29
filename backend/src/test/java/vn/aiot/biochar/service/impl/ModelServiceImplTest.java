package vn.aiot.biochar.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.IModelVersionDao;

class ModelServiceImplTest {

    private final UUID approver = UUID.randomUUID();

    private ModelServiceImpl service(IModelVersionDao versionDao) {
        return new ModelServiceImpl(null, versionDao, null, new Tv6Fixtures.ImmediateTransactions());
    }

    @Test
    void refusesToApproveVersionAlreadyRunningOnGateway() {
        IModelVersionDao versionDao = mock(IModelVersionDao.class);
        UUID versionId = UUID.randomUUID();
        when(versionDao.findById(versionId))
                .thenReturn(Optional.of(Tv6Fixtures.version(versionId, "DEPLOYED", "ANOMALY_DETECTION")));

        AppException exception = assertThrows(AppException.class,
                () -> service(versionDao).approve(versionId, approver));

        assertEquals(409, exception.status());
        verify(versionDao, never()).approve(any(), any());
    }

    @Test
    void refusesToApproveRejectedVersion() {
        IModelVersionDao versionDao = mock(IModelVersionDao.class);
        UUID versionId = UUID.randomUUID();
        when(versionDao.findById(versionId))
                .thenReturn(Optional.of(Tv6Fixtures.version(versionId, "REJECTED", "ANOMALY_DETECTION")));

        assertEquals(409, assertThrows(AppException.class,
                () -> service(versionDao).approve(versionId, approver)).status());
    }

    @Test
    void approvesTrainedVersionThroughDatabaseRule() {
        IModelVersionDao versionDao = mock(IModelVersionDao.class);
        UUID versionId = UUID.randomUUID();
        when(versionDao.findById(versionId))
                .thenReturn(Optional.of(Tv6Fixtures.version(versionId, "TRAINED", "ANOMALY_DETECTION")));

        assertEquals("APPROVED", service(versionDao).approve(versionId, approver).status());
        verify(versionDao).approve(versionId, approver);
    }

    @Test
    void rejectsApprovalWithoutKnownApprover() {
        assertEquals(401, assertThrows(AppException.class,
                () -> service(mock(IModelVersionDao.class)).approve(UUID.randomUUID(), null)).status());
    }
}
