package vn.aiot.biochar.common.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class UserTransactionServiceTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final TransactionTemplate transactionTemplate = new TransactionTemplate() {
        @Override
        public <T> T execute(TransactionCallback<T> action) {
            TransactionStatus status = new SimpleTransactionStatus();
            return action.doInTransaction(status);
        }
    };
    private final UserTransactionService service =
            new UserTransactionService(jdbcTemplate, transactionTemplate);

    @Test
    void gatewayTransactionSetsGatewayActorAndClearsUserActor() {
        UUID apiKeyId = UUID.randomUUID();

        String result = service.executeAsGateway(apiKeyId, "ota update", () -> "done");

        assertEquals("done", result);
        verify(jdbcTemplate).queryForObject(
                eq("SELECT set_config('app.audit_actor_id', ?, true)"), eq(String.class), eq(apiKeyId.toString()));
        verify(jdbcTemplate).queryForObject(
                eq("SELECT set_config('app.audit_actor_type', ?, true)"), eq(String.class), eq("GATEWAY"));
        verify(jdbcTemplate).queryForObject(
                eq("SELECT set_config('app.user_id', ?, true)"), eq(String.class), eq(""));
        verify(jdbcTemplate).queryForObject(
                eq("SELECT set_config('app.change_reason', ?, true)"), eq(String.class), eq("ota update"));
    }

    @Test
    void gatewayTransactionRequiresApiKeyActor() {
        assertThrows(IllegalArgumentException.class,
                () -> service.executeAsGateway(null, "ota update", () -> "unreachable"));
    }
}
