package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import java.math.BigDecimal;

public interface ITv5SqiDao {
    List<Map<String, Object>> sqiPlots();

    List<Map<String, Object>> sqiScores(UUID plotId, UUID definitionId, LocalDate from, LocalDate to);

    List<Map<String, Object>> sqiScore(UUID scoreId);

    List<Map<String, Object>> sqiDefinitions();

    List<Map<String, Object>> sqiIndicators();

    List<Map<String, Object>> sqiClasses();

    List<Map<String, Object>> sqiDatasets();

    List<Map<String, Object>> parameters();

    List<Map<String, Object>> soilHealthLabels();

    List<Map<String, Object>> sqiComparison(UUID definitionId);

    UUID createSqiDefinition(String code, String name, BigDecimal coverage, String description);

    UUID createSqiIndicator(
            UUID definitionId, String parameter, String source, String function,
            BigDecimal lower, BigDecimal upper, BigDecimal optimumLow, BigDecimal optimumHigh);

    void createSqiWeight(UUID definitionId, UUID indicatorId, BigDecimal weight);

    void createSqiClass(UUID definitionId, String classCode, BigDecimal min, BigDecimal max);

    boolean canActivateSqiDefinition(UUID definitionId);

    void lockSqiOperations();

    void retireActiveSqiDefinitions();

    void activateSqiDefinition(UUID definitionId, UUID actorId);

    Map<String, Object> sqiDatasetStatus(UUID definitionId, UUID datasetId);

    Integer calculateSqi(UUID definitionId, UUID datasetId);

    Integer assignSqiLabels(UUID definitionId, UUID datasetId);
}
