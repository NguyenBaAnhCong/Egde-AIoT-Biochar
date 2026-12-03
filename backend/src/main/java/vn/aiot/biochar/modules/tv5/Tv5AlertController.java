package vn.aiot.biochar.modules.tv5;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.modules.auth.AppUser;
import vn.aiot.biochar.dto.request.Tv5AlertRuleRequest;
import vn.aiot.biochar.dto.request.Tv5AlertStatusRequest;
import vn.aiot.biochar.dto.request.Tv5EvaluateAlertsRequest;
import vn.aiot.biochar.dto.request.Tv5RecommendationStatusRequest;

@RestController
@RequestMapping("/api/v1/tv5")
public class Tv5AlertController {

    private final Tv5AlertService alertService;

    public Tv5AlertController(Tv5AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAuthority('alert.read')")
    public ApiResponse<List<Map<String, Object>>> alerts(@RequestParam Map<String, String> filters) {
        Tv5AlertService.PageResult result = alertService.alerts(filters);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/alerts/summary")
    @PreAuthorize("hasAuthority('alert.read')")
    public ApiResponse<Map<String, Object>> summary() {
        return ApiResponse.of(alertService.summary());
    }

    @GetMapping("/alert-rules")
    @PreAuthorize("hasAuthority('alert.read')")
    public ApiResponse<List<Map<String, Object>>> rules() {
        return ApiResponse.of(alertService.rules());
    }

    @PatchMapping("/alerts/{alertId}")
    @PreAuthorize("hasAuthority('alert.write')")
    public ApiResponse<Map<String, Object>> patchAlert(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID alertId,
            @RequestBody Tv5AlertStatusRequest body) {
        return ApiResponse.of(alertService.changeAlert(actor.id(), alertId, body));
    }

    @PatchMapping("/recommendations/{recommendationId}")
    @PreAuthorize("hasAuthority('alert.write')")
    public ApiResponse<Map<String, Object>> changeRecommendation(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID recommendationId,
            @RequestBody Tv5RecommendationStatusRequest body) {
        return ApiResponse.of(alertService.changeRecommendation(actor.id(), recommendationId, body));
    }

    @PostMapping("/alert-rules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('alert.write')")
    public ApiResponse<Map<String, Object>> createRule(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Tv5AlertRuleRequest body) {
        return ApiResponse.of(alertService.createRule(actor.id(), body));
    }

    @PutMapping("/alert-rules/{ruleId}")
    @PreAuthorize("hasAuthority('alert.write')")
    public ApiResponse<Map<String, Object>> updateRule(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID ruleId,
            @RequestBody Tv5AlertRuleRequest body) {
        return ApiResponse.of(alertService.updateRule(actor.id(), ruleId, body));
    }

    @PostMapping("/alerts/evaluate")
    @PreAuthorize("hasAuthority('alert.write')")
    public ApiResponse<Map<String, Object>> evaluate(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody(required = false) Tv5EvaluateAlertsRequest body) {
        return ApiResponse.of(alertService.evaluate(actor.id(), body == null ? null : body.at()));
    }
}
