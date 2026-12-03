package vn.aiot.biochar.modules.laboratory;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import vn.aiot.biochar.dto.BulkActionResult;
import vn.aiot.biochar.dto.ImportResult;
import vn.aiot.biochar.dto.PageResult;
import vn.aiot.biochar.modules.auth.AppUser;

@RestController
@RequestMapping("/api/v1/laboratory")
public class LaboratoryController {

    private final LaboratoryService laboratoryService;

    public LaboratoryController(LaboratoryService laboratoryService) {
        this.laboratoryService = laboratoryService;
    }

    @GetMapping("/{resource}")
    @PreAuthorize("hasAuthority('laboratory.read')")
    public ApiResponse<List<Map<String, Object>>> list(
            @PathVariable String resource,
            @RequestParam Map<String, String> query) {
        PageResult result = laboratoryService.list(resource, query);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/sensor-vs-lab")
    @PreAuthorize("hasAuthority('laboratory.read')")
    public ApiResponse<Map<String, Object>> sensorVsLab(@RequestParam Map<String, String> query) {
        return ApiResponse.of(laboratoryService.sensorVsLab(query));
    }

    @GetMapping("/results/import-template")
    @PreAuthorize("hasAuthority('laboratory.read')")
    public ResponseEntity<byte[]> importTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"lab-results-template.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(laboratoryService.createImportTemplate());
    }

    @PostMapping("/results/import")
    @PreAuthorize("hasAuthority('laboratory.write')")
    public ApiResponse<ImportResult> importResults(
            @AuthenticationPrincipal AppUser actor,
            @Valid @RequestBody ImportRequest request) {
        return ApiResponse.of(laboratoryService.importResults(
                actor, request.fileBase64(), request.dryRun()));
    }

    @PostMapping("/results/bulk/{action}")
    @PreAuthorize("hasAnyAuthority('laboratory.write','laboratory.approve')")
    public ApiResponse<BulkActionResult> bulkAction(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String action,
            @Valid @RequestBody BulkActionRequest request) {
        return ApiResponse.of(laboratoryService.bulkAction(
                actor, action, request.ids(), request.reason()));
    }

    @PostMapping("/results/{id:[0-9a-fA-F-]{36}}/verify")
    @PreAuthorize("hasAuthority('laboratory.write')")
    public ApiResponse<Map<String, Object>> verify(
            @AuthenticationPrincipal AppUser actor, @PathVariable String id) {
        return ApiResponse.of(laboratoryService.applyResultAction(actor, id, "verify", null));
    }

    @PostMapping("/results/{id:[0-9a-fA-F-]{36}}/approve")
    @PreAuthorize("hasAuthority('laboratory.approve')")
    public ApiResponse<Map<String, Object>> approve(
            @AuthenticationPrincipal AppUser actor, @PathVariable String id) {
        return ApiResponse.of(laboratoryService.applyResultAction(actor, id, "approve", null));
    }

    @PostMapping("/results/{id:[0-9a-fA-F-]{36}}/reject")
    @PreAuthorize("hasAuthority('laboratory.approve')")
    public ApiResponse<Map<String, Object>> reject(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String id,
            @Valid @RequestBody RejectRequest request) {
        return ApiResponse.of(laboratoryService.applyResultAction(
                actor, id, "reject", request.reason()));
    }

    @GetMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('laboratory.read')")
    public ApiResponse<Map<String, Object>> get(
            @PathVariable String resource, @PathVariable String id) {
        return ApiResponse.of(laboratoryService.get(resource, id));
    }

    @PostMapping("/{resource}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('laboratory.write')")
    public ApiResponse<Map<String, Object>> create(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @Valid @RequestBody Map<String, Object> body) {
        return ApiResponse.of(laboratoryService.create(resource, actor, body));
    }

    @PatchMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('laboratory.write')")
    public ApiResponse<Map<String, Object>> patch(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(laboratoryService.update(resource, actor, id, body));
    }

    @PutMapping("/{resource}/{id}")
    @PreAuthorize("hasAuthority('laboratory.write')")
    public ApiResponse<Map<String, Object>> put(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(laboratoryService.update(resource, actor, id, body));
    }

    @DeleteMapping("/{resource}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('laboratory.write')")
    public void delete(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable String resource,
            @PathVariable String id) {
        laboratoryService.delete(resource, actor, id);
    }

    public record BulkActionRequest(List<String> ids, String reason) {
    }

    public record RejectRequest(String reason) {
    }

    public record ImportRequest(
            @JsonProperty("file_base64") String fileBase64,
            @JsonProperty("dry_run") Boolean dryRun) {
    }
}
