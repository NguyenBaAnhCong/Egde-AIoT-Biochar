package vn.aiot.biochar.dto.request;

import tools.jackson.databind.JsonNode;

public record Tv5CalculateSqiRequest(String definition, String dataset, JsonNode label) {
}
