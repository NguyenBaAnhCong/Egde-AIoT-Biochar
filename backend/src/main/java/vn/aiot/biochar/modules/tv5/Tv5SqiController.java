package vn.aiot.biochar.modules.tv5;

import java.util.List;
import java.util.Map;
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
import vn.aiot.biochar.dto.request.Tv5CalculateSqiRequest;
import vn.aiot.biochar.dto.request.Tv5SqiDefinitionRequest;
import vn.aiot.biochar.dto.response.Tv5SqiDefinitionCreated;

@RestController
@RequestMapping("/api/v1/tv5/sqi")
public class Tv5SqiController {

    private final Tv5SqiService sqiService;

    public Tv5SqiController(Tv5SqiService sqiService) {
        this.sqiService = sqiService;
    }

    @GetMapping("/plots")
    @PreAuthorize("hasAuthority('sqi.read')")
    public ApiResponse<List<Map<String, Object>>> plots() {
        return ApiResponse.of(sqiService.plots());
    }

    @GetMapping("/scores")
    @PreAuthorize("hasAuthority('sqi.read')")
    public ApiResponse<List<Map<String, Object>>> scores(
            @RequestParam(required = false) String plotId,
            @RequestParam(required = false) String definitionId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.of(sqiService.scores(plotId, definitionId, from, to));
    }

    @GetMapping("/scores/{scoreId}")
    @PreAuthorize("hasAuthority('sqi.read')")
    public ApiResponse<Map<String, Object>> score(@PathVariable UUID scoreId) {
        return ApiResponse.of(sqiService.score(scoreId));
    }

    @GetMapping("/configuration")
    @PreAuthorize("hasAuthority('sqi.read')")
    public ApiResponse<Map<String, Object>> configuration() {
        return ApiResponse.of(sqiService.configuration());
    }

    @GetMapping("/comparison")
    @PreAuthorize("hasAuthority('sqi.read')")
    public ApiResponse<List<Map<String, Object>>> comparison(@RequestParam String definitionId) {
        return ApiResponse.of(sqiService.comparison(definitionId));
    }

    @PostMapping("/definitions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('sqi.write')")
    public ApiResponse<Tv5SqiDefinitionCreated> createDefinition(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Tv5SqiDefinitionRequest body) {
        return ApiResponse.of(sqiService.createDefinition(actor.id(), body));
    }

    @PostMapping("/definitions/{definitionId}/activate")
    @PreAuthorize("hasAuthority('sqi.write')")
    public ApiResponse<Map<String, Object>> activate(
            @AuthenticationPrincipal AppUser actor, @PathVariable UUID definitionId) {
        return ApiResponse.of(sqiService.activate(actor.id(), definitionId));
    }

    @PostMapping("/calculate")
    @PreAuthorize("hasAuthority('sqi.write')")
    public ApiResponse<Map<String, Object>> calculate(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Tv5CalculateSqiRequest body) {
        return ApiResponse.of(sqiService.calculate(
                actor.id(), body, actor.permissions().contains("dataset.write")));
    }
}
