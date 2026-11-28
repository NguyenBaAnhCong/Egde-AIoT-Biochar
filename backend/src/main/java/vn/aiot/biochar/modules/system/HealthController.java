package vn.aiot.biochar.modules.system;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aiot.biochar.common.api.ApiResponse;
import vn.aiot.biochar.dao.SystemDao;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final SystemDao systemDao;

    public HealthController(SystemDao systemDao) {
        this.systemDao = systemDao;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> status = systemDao.health();
        status.put("status", "ok");
        return ApiResponse.of(status);
    }
}
