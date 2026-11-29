package vn.aiot.biochar.dao.impl;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.aiot.biochar.dao.IEdgeDeviceDao;
import vn.aiot.biochar.entity.EdgeDevice;

@Repository
public class EdgeDeviceDaoImpl implements IEdgeDeviceDao {

    private final JdbcTemplate jdbcTemplate;

    public EdgeDeviceDaoImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<EdgeDevice> getGateway(String gatewayCode) {
        return jdbcTemplate.query("""
                SELECT gateway_id, gateway_code, hardware_model, firmware_version, current_model_version_id, status
                FROM iot.gateways
                WHERE gateway_code = ?
                """, (rs, rowNum) -> new EdgeDevice(rs.getObject("gateway_id", UUID.class),
                rs.getString("gateway_code"), null, null, rs.getString("hardware_model"),
                rs.getString("firmware_version"), rs.getObject("current_model_version_id", UUID.class),
                rs.getString("status")), gatewayCode).stream().findFirst();
    }

    @Override
    public Optional<EdgeDevice> getNode(UUID nodeId, UUID gatewayId) {
        return jdbcTemplate.query("""
                SELECT n.node_id, n.gateway_id, g.gateway_code, n.node_code, n.mcu_model, n.firmware_version, n.status
                FROM iot.sensor_nodes n
                JOIN iot.gateways g ON g.gateway_id = n.gateway_id
                WHERE n.node_id = ? AND n.gateway_id = ?
                """, (rs, rowNum) -> new EdgeDevice(rs.getObject("gateway_id", UUID.class),
                rs.getString("gateway_code"), rs.getObject("node_id", UUID.class), rs.getString("node_code"),
                rs.getString("mcu_model"), rs.getString("firmware_version"), null, rs.getString("status")),
                nodeId, gatewayId).stream().findFirst();
    }

    @Override
    public void restoreFirmware(String gatewayCode, UUID nodeId, String version) {
        if (nodeId == null) {
            jdbcTemplate.update("UPDATE iot.gateways SET firmware_version = ? WHERE gateway_code = ?",
                    version, gatewayCode);
        } else {
            jdbcTemplate.update("UPDATE iot.sensor_nodes SET firmware_version = ? WHERE node_id = ?",
                    version, nodeId);
        }
    }
}
