package vn.aiot.biochar.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

class JdbcTv6OtaDaoTest {

    @Test
    void decodesHardwareArrayBeforeReturningDeploymentDetails() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        JsonMapper jsonMapper = JsonMapper.builder().build();
        UUID deploymentId = UUID.randomUUID();
        Map<String, Object> row = new HashMap<>();
        row.put("hardware_json", "[\"Raspberry Pi 5\"]");
        when(jdbcTemplate.queryForList(anyString(), eq(deploymentId))).thenReturn(List.of(row));

        JdbcTv6OtaDao dao = new JdbcTv6OtaDao(jdbcTemplate, jsonMapper);

        Map<String, Object> deployment = dao.deployment(deploymentId).orElseThrow();

        assertEquals(List.of("Raspberry Pi 5"), deployment.get("compatible_hardware"));
        verify(jdbcTemplate).queryForList(
                argThat(sql -> sql.contains("array_to_json(p.compatible_hardware)::text AS hardware_json")),
                eq(deploymentId));
    }
}
