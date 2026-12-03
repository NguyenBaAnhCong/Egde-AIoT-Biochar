package vn.aiot.biochar.modules.users;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.UserDao;
import vn.aiot.biochar.modules.auth.UserContextService;

class UserAdminServiceTest {

    private final UserDao userDao = mock(UserDao.class);
    private final UserTransactionService transactions = mock(UserTransactionService.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final UserContextService userContextService = mock(UserContextService.class);
    private final UserAdminService service =
            new UserAdminService(userDao, transactions, passwordEncoder, userContextService);

    @BeforeEach
    void executeTransactionOperation() {
        doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(2)).get())
                .when(transactions).execute(any(), anyString(), any());
    }

    @Test
    void deleteRemovesUserAndInvalidatesItsAuthorizationCache() {
        UUID actorId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userDao.lockUserAndAdminRole(userId)).thenReturn(true);
        when(userDao.hasAdminRole(userId)).thenReturn(false);
        when(userDao.delete(userId)).thenReturn(1);

        service.delete(actorId, userId);

        verify(userDao).delete(userId);
        verify(userContextService).invalidate(userId);
    }

    @Test
    void deleteRejectsDeletingCurrentUser() {
        UUID actorId = UUID.randomUUID();
        when(userDao.lockUserAndAdminRole(actorId)).thenReturn(true);

        AppException exception = assertThrows(AppException.class, () -> service.delete(actorId, actorId));

        assertEquals(400, exception.status());
        assertEquals("SELF_DELETE", exception.code());
        verify(userDao, never()).delete(actorId);
    }

    @Test
    void deletePreservesLastActiveAdministrator() {
        UUID actorId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userDao.lockUserAndAdminRole(userId)).thenReturn(true);
        when(userDao.hasAdminRole(userId)).thenReturn(true);
        when(userDao.countOtherActiveAdmins(userId)).thenReturn(0);

        AppException exception = assertThrows(AppException.class, () -> service.delete(actorId, userId));

        assertEquals(409, exception.status());
        assertEquals("LAST_ADMIN", exception.code());
        verify(userDao, never()).delete(userId);
    }

    @Test
    void deleteExplainsForeignKeyReferences() {
        UUID actorId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userDao.lockUserAndAdminRole(userId)).thenReturn(true);
        when(userDao.hasAdminRole(userId)).thenReturn(false);
        doThrow(new DataIntegrityViolationException("foreign key", new SQLException("referenced", "23503")))
                .when(userDao).delete(userId);

        AppException exception = assertThrows(AppException.class, () -> service.delete(actorId, userId));

        assertEquals(409, exception.status());
        assertEquals("USER_IN_USE", exception.code());
        verify(userContextService, never()).invalidate(eq(userId));
    }
}
