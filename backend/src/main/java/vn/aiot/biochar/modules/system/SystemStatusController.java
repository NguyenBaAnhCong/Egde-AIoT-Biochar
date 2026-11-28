package vn.aiot.biochar.modules.system;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dao.SystemDao;

@RestController
@RequestMapping("/api/v1/system")
public class SystemStatusController {

    private final SystemDao systemDao;
    private final Environment environment;
    private final long startedAt = System.nanoTime();

    public SystemStatusController(SystemDao systemDao, Environment environment) {
        this.systemDao = systemDao;
        this.environment = environment;
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('iam.read')")
    public ApiResponse<SystemStatus> status() {
        Map<String, Object> database = systemDao.databaseInfo();
        Map<String, Object> counts = systemDao.counts();
        List<MigrationView> migrations = systemDao.migrationTableExists()
                ? systemDao.migrations().stream()
                        .map(row -> new MigrationView(row.filename(), row.appliedAt()))
                        .toList()
                : List.of();
        String[] profiles = environment.getActiveProfiles();
        String profile = profiles.length == 0 ? "development" : String.join(",", profiles);
        ServerStatus server = new ServerStatus(
                System.getProperty("java.version"),
                (System.nanoTime() - startedAt) / 1_000_000_000,
                profile);
        return ApiResponse.of(new SystemStatus(server, database, counts, migrations));
    }

    public record ServerStatus(
            @JsonProperty("java_version") String javaVersion,
            @JsonProperty("uptime_seconds") long uptimeSeconds,
            String environment) {
    }

    public record MigrationView(String filename, @JsonProperty("applied_at") Timestamp appliedAt) {
    }

    public record SystemStatus(
            ServerStatus server,
            Map<String, Object> database,
            Map<String, Object> counts,
            List<MigrationView> migrations) {
    }
}
