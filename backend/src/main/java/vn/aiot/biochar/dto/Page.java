package vn.aiot.biochar.dto;

import java.util.List;

public record Page<T>(List<T> rows, int page, int limit, long total) {
}
