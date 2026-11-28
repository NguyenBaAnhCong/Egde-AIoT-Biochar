package vn.aiot.biochar.dto;

import java.util.List;
import java.util.Map;

public record PageResult(List<Map<String, Object>> rows, int page, int limit, long total) {
}
