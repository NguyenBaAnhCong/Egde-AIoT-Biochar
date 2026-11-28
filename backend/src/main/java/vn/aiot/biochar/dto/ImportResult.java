package vn.aiot.biochar.dto;

import java.util.List;
import java.util.Map;

public record ImportResult(
        int total,
        int valid,
        List<ImportRowError> errors,
        int inserted,
        List<Map<String, Object>> preview) {
}
