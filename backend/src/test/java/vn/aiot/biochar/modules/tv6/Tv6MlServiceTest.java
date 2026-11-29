package vn.aiot.biochar.modules.tv6;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.Tv6MlDao;

class Tv6MlServiceTest {

    private final UUID approver = UUID.randomUUID();

    @Test
    void refusesToApproveVersionAlreadyRunningOnGateway() {
        Tv6MlDao dao = mock(Tv6MlDao.class);
        UUID versionId = UUID.randomUUID();
        when(dao.modelVersion(versionId)).thenReturn(Optional.of(Map.of("status", "DEPLOYED")));

        Tv6MlService service = new Tv6MlService(dao, new ImmediateTransactions());

        AppException exception = assertThrows(AppException.class, () -> service.approve(versionId, approver));

        assertEquals(409, exception.status());
        verify(dao, never()).approveVersion(any(), any());
    }

    @Test
    void refusesToApproveRejectedVersion() {
        Tv6MlDao dao = mock(Tv6MlDao.class);
        UUID versionId = UUID.randomUUID();
        when(dao.modelVersion(versionId)).thenReturn(Optional.of(Map.of("status", "REJECTED")));

        Tv6MlService service = new Tv6MlService(dao, new ImmediateTransactions());

        assertEquals(409, assertThrows(AppException.class, () -> service.approve(versionId, approver)).status());
    }

    @Test
    void approvesTrainedVersionThroughDatabaseRule() {
        Tv6MlDao dao = mock(Tv6MlDao.class);
        UUID versionId = UUID.randomUUID();
        when(dao.modelVersion(versionId)).thenReturn(Optional.of(Map.of("status", "TRAINED")));

        Tv6MlService service = new Tv6MlService(dao, new ImmediateTransactions());
        service.approve(versionId, approver);

        verify(dao).approveVersion(versionId, approver);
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
