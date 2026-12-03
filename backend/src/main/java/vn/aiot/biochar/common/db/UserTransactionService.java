package vn.aiot.biochar.common.db;

import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class UserTransactionService {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public UserTransactionService(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    public <T> T execute(UUID userId, String reason, Supplier<T> operation) {
        return executeWithActor(userId, userId == null ? "SYSTEM" : "USER", reason, operation);
    }

    public <T> T executeAsGateway(UUID apiKeyId, String reason, Supplier<T> operation) {
        if (apiKeyId == null) {
            throw new IllegalArgumentException("apiKeyId is required for gateway audit context");
        }
        return executeWithActor(apiKeyId, "GATEWAY", reason, operation);
    }

    private <T> T executeWithActor(
            UUID actorId, String actorType, String reason, Supplier<T> operation) {
        return transactionTemplate.execute(status -> {
            String actorValue = actorId == null ? "" : actorId.toString();
            jdbcTemplate.queryForObject(
                    "SELECT set_config('app.audit_actor_id', ?, true)", String.class, actorValue);
            jdbcTemplate.queryForObject(
                    "SELECT set_config('app.audit_actor_type', ?, true)", String.class, actorType);
            jdbcTemplate.queryForObject(
                    "SELECT set_config('app.user_id', ?, true)", String.class,
                    "USER".equals(actorType) ? actorValue : "");
            if (reason != null && !reason.isBlank()) {
                jdbcTemplate.queryForObject(
                        "SELECT set_config('app.change_reason', ?, true)", String.class, reason);
            }
            return operation.get();
        });
    }
}
