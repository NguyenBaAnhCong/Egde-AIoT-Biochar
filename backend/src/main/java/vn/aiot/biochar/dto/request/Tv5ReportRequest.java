package vn.aiot.biochar.dto.request;

public record Tv5ReportRequest(String type, String format, String experiment,
        String treatment, String season, String from, String to) {
}
