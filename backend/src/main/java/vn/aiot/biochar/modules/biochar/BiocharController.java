package vn.aiot.biochar.modules.biochar;

import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import vn.aiot.biochar.dto.PageResult;
import vn.aiot.biochar.modules.auth.AppUser;

@RestController
@RequestMapping("/api/v1/biochar")
public class BiocharController {

    private final BiocharService biocharService;

    public BiocharController(BiocharService biocharService) {
        this.biocharService = biocharService;
    }

    @GetMapping("/{resource}")
    @PreAuthorize("hasAuthority('biochar.read')")
    public ApiResponse<List<Map<String, Object>>> list(
            @PathVariable String resource,
            @RequestParam Map<String, String> query) {
        PageResult result = biocharService.list(resource, query);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/batches/{id}/trace")
    @PreAuthorize("hasAuthority('biochar.read')")
    public ApiResponse<Map<String, Object>> traceBatch(@PathVariable String id) {
        return ApiResponse.of(biocharService.traceBatch(id));
    }

    @GetMapping("/enrichment-batches/{id}/trace")
    @PreAuthorize("hasAuthority('biochar.read')")
    public ApiResponse<Map<String, Object>> traceEnrichmentBatch(@PathVariable String id) {
        return ApiResponse.of(biocharService.traceEnrichmentBatch(id));
    }

    @GetMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('biochar.read')")
    public ApiResponse<Map<String, Object>> get(
            @PathVariable String resource, @PathVariable String id) {
        return ApiResponse.of(biocharService.get(resource, id));
    }

    @PostMapping("/{resource}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('biochar.write')")
    public ApiResponse<Map<String, Object>> create(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @Valid @RequestBody Map<String, Object> body) {
        return ApiResponse.of(biocharService.create(resource, actor.id(), body));
    }

    @PatchMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('biochar.write')")
    public ApiResponse<Map<String, Object>> patch(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(biocharService.update(resource, actor.id(), id, body));
    }

    @PutMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('biochar.write')")
    public ApiResponse<Map<String, Object>> put(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(biocharService.update(resource, actor.id(), id, body));
    }

    @DeleteMapping("/{resource}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('biochar.write')")
    public void delete(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id) {
        biocharService.delete(resource, actor.id(), id);
    }
}
