package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record Tv5ReportCreated(@JsonProperty("report_id") UUID reportId, String status) {
}
