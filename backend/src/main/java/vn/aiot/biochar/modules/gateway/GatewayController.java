package vn.aiot.biochar.modules.gateway;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.modules.auth.ApiKeyPrincipal;

@RestController
@RequestMapping("/api/v1/gateway")
public class GatewayController {

    private final GatewayService gatewayService;

    public GatewayController(GatewayService gatewayService) {
        this.gatewayService = gatewayService;
    }

    @PostMapping("/ingest")
    @PreAuthorize("hasAuthority('SCOPE_iot.ingest')")
    public ResponseEntity<ApiResponse<GatewayService.IngestResult>> ingest(
            @AuthenticationPrincipal ApiKeyPrincipal apiKey,
            @Valid @RequestBody IngestRequest request) {
        GatewayService.IngestResult result = gatewayService.ingest(apiKey, request.toServiceRequest());
        HttpStatus status = result.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(ApiResponse.of(result));
    }

    public record IngestRequest(
            @JsonProperty("sensor_code") @NotBlank @Size(max = 32) String sensorCode,
            @JsonProperty("measured_at") @NotNull OffsetDateTime measuredAt,
            @JsonProperty("seq_no") @PositiveOrZero Long sequenceNumber,
            @JsonProperty("battery_v") @DecimalMin("0") @DecimalMax("99.99") BigDecimal batteryVoltage,
            @JsonProperty("rssi_dbm") @Min(-32768) @Max(32767) Integer rssiDbm,
            @JsonProperty("snr_db") @DecimalMin("-999.99") @DecimalMax("999.99") BigDecimal snrDb,
            @NotNull Map<String, BigDecimal> raw) {

        GatewayService.IngestRequest toServiceRequest() {
            return new GatewayService.IngestRequest(
                    sensorCode, measuredAt, sequenceNumber, batteryVoltage, rssiDbm, snrDb, raw);
        }
    }
}
