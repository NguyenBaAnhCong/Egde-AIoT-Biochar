package vn.aiot.biochar.wrapper;

import java.util.UUID;

/**
 * Bộ lọc tra cứu kết quả suy luận.
 */
public record InferenceFilter(UUID modelVersionId, String gatewayCode, Boolean anomalous, int limit) {
}
