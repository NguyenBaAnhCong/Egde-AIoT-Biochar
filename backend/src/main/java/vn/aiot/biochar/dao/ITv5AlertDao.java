package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.OffsetDateTime;
import vn.aiot.biochar.entity.Tv5AlertRule;

public interface ITv5AlertDao {
    Map<String, Object> alertSummary();

    Long countAlerts(String status, String severity, String source);

    List<Map<String, Object>> alerts(String status, String severity, String source, int limit, long offset);

    List<Map<String, Object>> alertRules();

    Map<String, Object> alertRule(UUID ruleId);

    UUID createAlertRule(Tv5AlertRule rule, UUID actorId);

    int updateAlertRule(UUID ruleId, Tv5AlertRule rule);

    int changeAlert(UUID alertId, String status, UUID actorId, String note);

    int changeRecommendation(UUID recommendationId, String status, UUID actorId);

    void lockAlertEvaluation();

    Integer evaluateAlertRules(OffsetDateTime at);

    List<Map<String, Object>> evaluatedAlerts();
}
