package vn.aiot.biochar.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record Tv5SqiDefinitionCreated(@JsonProperty("definition_id") UUID definitionId) {
}
