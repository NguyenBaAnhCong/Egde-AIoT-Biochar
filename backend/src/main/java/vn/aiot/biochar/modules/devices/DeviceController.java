package vn.aiot.biochar.modules.devices;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.modules.auth.AppUser;

@RestController
@RequestMapping("/api/v1/devices")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('iot.read', 'SCOPE_iot.read')")
    public ApiResponse<DeviceList> listDevices() {
        List<Map<String, Object>> devices = deviceService.listDevices();
        return ApiResponse.of(new DeviceList(devices.size(), devices));
    }

    @GetMapping("/readings")
    @PreAuthorize("hasAnyAuthority('iot.read', 'SCOPE_iot.read')")
    public ApiResponse<ReadingList> listReadings(
            @RequestParam(required = false) UUID node_id,
            @RequestParam(required = false) UUID sensor_id,
            @RequestParam(required = false) UUID plot_id,
            @RequestParam(required = false) OffsetDateTime from,
            @RequestParam(required = false) OffsetDateTime to,
            @RequestParam(defaultValue = "100") int limit) {
        List<Map<String, Object>> readings = deviceService.listReadings(node_id, sensor_id, plot_id, from, to, limit);
        return ApiResponse.of(new ReadingList(readings.size(), readings));
    }

    @GetMapping("/nodes/{nodeId}/configs")
    @PreAuthorize("hasAnyAuthority('iot.read', 'SCOPE_iot.read')")
    public ApiResponse<ConfigList> listConfigs(@PathVariable UUID nodeId) {
        List<Map<String, Object>> configs = deviceService.listConfigs(nodeId);
        return ApiResponse.of(new ConfigList(nodeId, configs.size(), configs));
    }

    @PostMapping("/nodes/{nodeId}/configs")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('iot.write')")
    public ApiResponse<Map<String, Object>> createConfig(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID nodeId,
            @Valid @RequestBody DeviceConfigRequest request) {
        Map<String, Object> config = deviceService.createConfig(
                actor.id(), nodeId, request.toServiceRequest());
        return ApiResponse.of(config);
    }

    public record DeviceList(int count, List<Map<String, Object>> devices) {
    }

    public record ReadingList(int count, List<Map<String, Object>> readings) {
    }

    public record ConfigList(UUID node_id, int count, List<Map<String, Object>> configs) {
    }

    public record DeviceConfigRequest(
            UUID sensor_id,
            @NotNull @Min(1) Integer config_version,
            @NotNull @Min(60) @Max(900) Integer sampling_interval_s,
            @Min(7) @Max(12)
            Integer lora_spreading_factor,
            @Min(-32768) @Max(32767)
            Integer tx_power_dbm,
            Map<String, Object> edge_thresholds) {

        DeviceService.ConfigRequest toServiceRequest() {
            return new DeviceService.ConfigRequest(
                    sensor_id, config_version, sampling_interval_s,
                    lora_spreading_factor, tx_power_dbm, edge_thresholds);
        }
    }
}
