package vn.aiot.biochar.modules.calibration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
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
@RequestMapping("/api/v1/calibration")
public class CalibrationController {

    private final CalibrationService calibrationService;

    public CalibrationController(CalibrationService calibrationService) {
        this.calibrationService = calibrationService;
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('calibration.write')")
    public ApiResponse<java.util.Map<String, Object>> createSession(
            @AuthenticationPrincipal AppUser actor,
            @Valid @RequestBody SessionRequest request) {
        return ApiResponse.of(calibrationService.createSession(actor.id(), request.toServiceRequest()));
    }

    @PostMapping("/sessions/{sessionId}/points")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('calibration.write')")
    public ApiResponse<java.util.Map<String, Object>> createPoint(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID sessionId,
            @Valid @RequestBody PointRequest request) {
        return ApiResponse.of(calibrationService.createPoint(
                actor.id(), sessionId, request.toServiceRequest()));
    }

    @PostMapping("/sessions/{sessionId}/compute")
    @PreAuthorize("hasAuthority('calibration.write')")
    public ApiResponse<CalibrationService.ComputeResponse> compute(
            @AuthenticationPrincipal AppUser actor, @PathVariable UUID sessionId) {
        return ApiResponse.of(calibrationService.compute(actor.id(), sessionId));
    }

    @GetMapping("/sessions/{sessionId}/results")
    @PreAuthorize("hasAuthority('calibration.read')")
    public ApiResponse<CalibrationService.ResultsResponse> results(@PathVariable UUID sessionId) {
        return ApiResponse.of(calibrationService.results(sessionId));
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('calibration.read')")
    public ApiResponse<CalibrationService.SessionList> sessions(
            @RequestParam(required = false) UUID sensor_id,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.of(calibrationService.sessions(sensor_id, limit));
    }

    public record SessionRequest(
            @NotNull UUID sensor_id,
            UUID reference_device_id,
            @Pattern(regexp = "LAB|FIELD|DRIFT_CHECK|REPEATABILITY") String session_type,
            @NotNull OffsetDateTime performed_at,
            @DecimalMin("-999.99") @DecimalMax("999.99")
            BigDecimal ambient_temp_c,
            @Size(max = 2000) String notes) {

        CalibrationService.SessionRequest toServiceRequest() {
            return new CalibrationService.SessionRequest(
                    sensor_id,
                    reference_device_id,
                    session_type == null ? "LAB" : session_type,
                    performed_at,
                    ambient_temp_c,
                    notes);
        }
    }

    public record PointRequest(
            @NotNull @Pattern(regexp = "PH|EC|MOISTURE|SOIL_TEMP|N|P|K") String parameter_code,
            @NotNull BigDecimal reference_value,
            @NotNull BigDecimal sensor_value,
            @Min(1) @Max(32767) Short replicate_no,
            OffsetDateTime measured_at) {

        CalibrationService.PointRequest toServiceRequest() {
            return new CalibrationService.PointRequest(
                    parameter_code,
                    reference_value,
                    sensor_value,
                    replicate_no == null ? (short) 1 : replicate_no,
                    measured_at);
        }
    }
}
