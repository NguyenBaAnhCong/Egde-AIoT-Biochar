package vn.aiot.biochar.dao.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.aiot.biochar.entity.OtaDeployment;

class OtaDeploymentDaoImplTest {

    @Test
    void mapsHardwareArrayAndNullableColumns() throws Exception {
        UUID deploymentId = UUID.randomUUID();
        Map<String, Object> row = new HashMap<>();
        row.put("deployment_id", deploymentId);
        row.put("status", "VERIFY");
        row.put("progress_pct", new BigDecimal("95.00"));
        row.put("compatible_hardware", new String[] {"Raspberry Pi 5", "Raspberry Pi 4"});

        OtaDeployment deployment = new OtaDeploymentDaoImpl(null, null).rowMapper().mapRow(resultSet(row), 0);

        assertEquals(deploymentId, deployment.deploymentId());
        assertEquals(List.of("Raspberry Pi 5", "Raspberry Pi 4"), deployment.compatibleHardware());
        assertEquals(new BigDecimal("95.00"), deployment.progressPct());
        assertNull(deployment.rollbackSuccess());
        assertNull(deployment.nodeId());
    }

    @Test
    void rollbackResultCastsNullableFlagSoPostgresCanTypeIt() {
        String[] sent = new String[1];
        JdbcTemplate recorder = new JdbcTemplate() {
            @Override
            public int update(String sql, Object... args) {
                sent[0] = sql;
                return 1;
            }
        };

        new OtaDeploymentDaoImpl(recorder, null).setRollbackResult(UUID.randomUUID(), null, null);

        assertTrue(sent[0].contains("CAST(? AS boolean) IS NULL"), sent[0]);
    }

    /** ResultSet giả chỉ trả về các cột có trong map, còn lại là NULL. */
    static ResultSet resultSet(Map<String, Object> row) {
        return (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(), new Class<?>[] {ResultSet.class},
                (proxy, method, args) -> {
                    Object value = args != null && args.length > 0 ? row.get(String.valueOf(args[0])) : null;
                    return switch (method.getName()) {
                        case "getArray" -> value == null ? null : array((Object[]) value);
                        case "getObject", "getString", "getBigDecimal" -> value;
                        default -> null;
                    };
                });
    }

    private static Array array(Object[] values) {
        return (Array) Proxy.newProxyInstance(Array.class.getClassLoader(), new Class<?>[] {Array.class},
                (proxy, method, args) -> "getArray".equals(method.getName()) ? values : null);
    }
}
