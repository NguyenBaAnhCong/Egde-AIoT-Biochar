package vn.aiot.biochar.dto;

import java.util.List;

public record UserPage(List<UserView> data, int page, int limit, long total) {
}
