package vn.aiot.biochar.modules.tv5;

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
import vn.aiot.biochar.dto.request.Tv5ReportRequest;
import vn.aiot.biochar.dto.response.Tv5ReportCreated;

@RestController
@RequestMapping("/api/v1/tv5/reports")
public class Tv5ReportController {

    private final Tv5ReportService reportService;

    public Tv5ReportController(Tv5ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('reporting.read')")
    public ApiResponse<List<Map<String, Object>>> reports(@RequestParam Map<String, String> filters) {
        Tv5ReportService.PageResult result = reportService.reports(filters);
        return ApiResponse.page(
                result.rows(),
                new ApiResponse.PageMeta(result.page(), result.limit(), result.total()));
    }

    @GetMapping("/options")
    @PreAuthorize("hasAuthority('reporting.write')")
    public ApiResponse<Map<String, Object>> options() {
        return ApiResponse.of(reportService.options());
    }

    @GetMapping("/kpis")
    @PreAuthorize("hasAuthority('reporting.read')")
    public ApiResponse<List<Map<String, Object>>> kpis() {
        return ApiResponse.of(reportService.kpis());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('reporting.write')")
    public ApiResponse<Tv5ReportCreated> create(
            @AuthenticationPrincipal AppUser actor,
            @RequestBody Tv5ReportRequest body) {
        return ApiResponse.of(reportService.create(actor.id(), body));
    }

    @GetMapping("/{reportId}/file")
    @PreAuthorize("hasAuthority('reporting.read')")
    public ResponseEntity<byte[]> download(@PathVariable UUID reportId) {
        Tv5ReportService.Download file = reportService.download(reportId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.content());
    }
}
