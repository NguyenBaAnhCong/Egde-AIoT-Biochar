package vn.aiot.biochar.modules.dataquality;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
@RequestMapping("/api/v1/quality")
public class DataQualityController {

    private final DataQualityService dataQualityService;

    public DataQualityController(DataQualityService dataQualityService) {
        this.dataQualityService = dataQualityService;
    }

    @GetMapping("/rules")
    @PreAuthorize("hasAuthority('data_quality.read')")
    public ApiResponse<List<Map<String, Object>>> rules() {
        return ApiResponse.of(dataQualityService.rules());
    }

    @PostMapping("/rules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('data_quality.write')")
    public ApiResponse<Map<String, Object>> createRule(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(dataQualityService.createRule(actor.id(), body));
    }

    @PatchMapping("/rules/{ruleId}")
    @PreAuthorize("hasAuthority('data_quality.write')")
    public ApiResponse<Map<String, Object>> updateRule(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID ruleId,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(dataQualityService.updateRule(actor.id(), ruleId, body));
    }

    @PostMapping("/checks")
    @PreAuthorize("hasAuthority('data_quality.write')")
    public ApiResponse<Map<String, Object>> runChecks(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(dataQualityService.runChecks(actor.id(), body));
    }

    @GetMapping("/checks")
    @PreAuthorize("hasAuthority('data_quality.read')")
    public ApiResponse<List<Map<String, Object>>> checks() {
        return ApiResponse.of(dataQualityService.checks());
    }

    @GetMapping("/issues")
    @PreAuthorize("hasAuthority('data_quality.read')")
    public ApiResponse<List<Map<String, Object>>> issues(@RequestParam Map<String, String> filters) {
        DataQualityService.PageResult result = dataQualityService.issues(filters);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @PostMapping("/issues/{issueId}/{action}")
    @PreAuthorize("hasAuthority('data_quality.write')")
    public ApiResponse<Map<String, Object>> issueAction(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable long issueId,
            @PathVariable String action,
            @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.of(dataQualityService.issueAction(
                actor.id(), issueId, action, body == null ? Map.of() : body));
    }

    @GetMapping("/audit")
    @PreAuthorize("hasAuthority('data_quality.read')")
    public ApiResponse<List<Map<String, Object>>> audit(@RequestParam Map<String, String> filters) {
        DataQualityService.PageResult result = dataQualityService.audit(filters);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('data_quality.read')")
    public ApiResponse<Map<String, Object>> stats(
            @RequestParam(required = false) OffsetDateTime from,
            @RequestParam(required = false) OffsetDateTime to) {
        return ApiResponse.of(dataQualityService.stats(from, to));
    }

    @GetMapping("/kpis")
    @PreAuthorize("hasAuthority('data_quality.read')")
    public ApiResponse<List<Map<String, Object>>> kpis() {
        return ApiResponse.of(dataQualityService.kpis());
    }
}
