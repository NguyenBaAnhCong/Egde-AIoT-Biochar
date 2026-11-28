package vn.aiot.biochar.modules.dataset;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/datasets")
public class DatasetController {

    private final DatasetService datasetService;

    public DatasetController(DatasetService datasetService) {
        this.datasetService = datasetService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<List<Map<String, Object>>> list(@RequestParam Map<String, String> filters) {
        DatasetService.PageResult result = datasetService.list(filters);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/labels")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<List<Map<String, Object>>> labels() {
        return ApiResponse.of(datasetService.labels());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('dataset.write')")
    public ApiResponse<Map<String, Object>> create(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(datasetService.create(actor.id(), body));
    }

    @GetMapping("/{datasetId}")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<Map<String, Object>> get(@PathVariable UUID datasetId) {
        return ApiResponse.of(datasetService.get(datasetId));
    }

    @GetMapping("/{datasetId}/versions")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<List<Map<String, Object>>> versions(@PathVariable UUID datasetId) {
        return ApiResponse.of(datasetService.versions(datasetId));
    }

    @PostMapping("/{datasetId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('dataset.write')")
    public ApiResponse<Map<String, Object>> createVersion(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID datasetId,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(datasetService.createVersion(actor.id(), datasetId, body));
    }

    @GetMapping("/versions/{versionId}/readiness")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<Map<String, Object>> readiness(@PathVariable UUID versionId) {
        return ApiResponse.of(datasetService.readiness(versionId));
    }

    @PostMapping("/versions/{versionId}/build")
    @PreAuthorize("hasAuthority('dataset.write')")
    public ApiResponse<Map<String, Object>> build(
            @AuthenticationPrincipal AppUser actor, @PathVariable UUID versionId) {
        return ApiResponse.of(datasetService.build(actor.id(), versionId));
    }

    @PostMapping("/versions/{versionId}/freeze")
    @PreAuthorize("hasAuthority('dataset.write')")
    public ApiResponse<Map<String, Object>> freeze(
            @AuthenticationPrincipal AppUser actor, @PathVariable UUID versionId) {
        return ApiResponse.of(datasetService.freeze(actor.id(), versionId));
    }

    @GetMapping("/versions/{versionId}/distribution")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<List<Map<String, Object>>> distribution(@PathVariable UUID versionId) {
        return ApiResponse.of(datasetService.distribution(versionId));
    }

    @GetMapping("/versions/{versionId}/records")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ApiResponse<List<Map<String, Object>>> records(
            @PathVariable UUID versionId,
            @RequestParam Map<String, String> filters) {
        DatasetService.PageResult result = datasetService.records(versionId, filters);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @PostMapping("/versions/{versionId}/records/{recordId}/label")
    @PreAuthorize("hasAuthority('dataset.write')")
    public ApiResponse<Map<String, Object>> labelRecord(
            @AuthenticationPrincipal AppUser actor,
            @PathVariable UUID versionId,
            @PathVariable UUID recordId,
            @RequestBody Map<String, Object> body) {
        return ApiResponse.of(datasetService.labelRecord(actor.id(), versionId, recordId, body));
    }

    @GetMapping("/versions/{versionId}/export.csv")
    @PreAuthorize("hasAuthority('dataset.read')")
    public ResponseEntity<byte[]> exportCsv(@PathVariable UUID versionId) {
        byte[] content = datasetService.exportCsv(versionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("dataset-" + versionId + ".csv")
                                .build()
                                .toString())
                .body(content);
    }
}
