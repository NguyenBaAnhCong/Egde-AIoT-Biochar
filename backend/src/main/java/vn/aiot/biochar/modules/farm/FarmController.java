package vn.aiot.biochar.modules.farm;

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
@RequestMapping("/api/v1/farm")
public class FarmController {

    private final FarmService farmService;

    public FarmController(FarmService farmService) {
        this.farmService = farmService;
    }

    @GetMapping("/{resource}")
    @PreAuthorize("hasAuthority('farm.read')")
    public ApiResponse<List<Map<String, Object>>> list(
            @PathVariable String resource,
            @RequestParam Map<String, String> query) {
        PageResult result = farmService.list(resource, query);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('farm.read')")
    public ApiResponse<Map<String, Object>> get(
            @PathVariable String resource, @PathVariable String id) {
        return ApiResponse.of(farmService.get(resource, id));
    }

    @PostMapping("/{resource}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('farm.write')")
    public ApiResponse<Map<String, Object>> create(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @Valid @RequestBody Map<String, Object> body) {
        return ApiResponse.of(farmService.create(resource, actor.id(), body));
    }

    @PatchMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('farm.write')")
    public ApiResponse<Map<String, Object>> patch(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(farmService.update(resource, actor.id(), id, body));
    }

    @PutMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('farm.write')")
    public ApiResponse<Map<String, Object>> put(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(farmService.update(resource, actor.id(), id, body));
    }

    @DeleteMapping("/{resource}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('farm.write')")
    public void delete(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id) {
        farmService.delete(resource, actor.id(), id);
    }
}
