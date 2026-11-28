package vn.aiot.biochar.modules.tv5;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tv5.jobs.enabled", havingValue = "true")
public class Tv5JobScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(Tv5JobScheduler.class);

    private final Tv5SqiService sqiService;
    private final Tv5AlertService alertService;
    private final Tv5NotificationService notificationService;
    private final String datasetId;

    public Tv5JobScheduler(
            Tv5SqiService sqiService,
            Tv5AlertService alertService,
            Tv5NotificationService notificationService,
            @Value("${tv5.jobs.dataset-id:}") String datasetId) {
        this.sqiService = sqiService;
        this.alertService = alertService;
        this.notificationService = notificationService;
        this.datasetId = datasetId;
    }

    @Scheduled(
            fixedDelayString = "${tv5.jobs.sqi-delay-ms:86400000}",
            initialDelayString = "${tv5.jobs.sqi-initial-delay-ms:60000}")
    public void calculateSqi() {
        if (datasetId.isBlank()) {
            LOGGER.info("TV5 SQI job skipped: TV5_DATASET_ID is not configured.");
            return;
        }
        try {
            Map<String, Object> result = sqiService.calculateScheduled(UUID.fromString(datasetId));
            LOGGER.info("TV5 SQI job completed: {} scores, {} labels.",
                    result.get("scores"), result.get("labels"));
        } catch (RuntimeException exception) {
            LOGGER.error("TV5 SQI job failed.", exception);
        }
    }

    @Scheduled(
            fixedDelayString = "${tv5.jobs.alert-delay-ms:900000}",
            initialDelayString = "${tv5.jobs.alert-initial-delay-ms:30000}")
    public void evaluateAlerts() {
        try {
            Map<String, Object> result = alertService.evaluateScheduled();
            Object value = result.get("alerts");
            List<Map<String, Object>> alerts = new ArrayList<>();
            if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Map<String, Object> alert = new LinkedHashMap<>();
                        map.forEach((key, field) -> {
                            if (key instanceof String name) {
                                alert.put(name, field);
                            }
                        });
                        alerts.add(alert);
                    }
                }
            }
            notificationService.notifyAlerts(alerts);
            LOGGER.info("TV5 alert job completed: {} new alerts.", result.get("created"));
        } catch (RuntimeException exception) {
            LOGGER.error("TV5 alert job failed.", exception);
        }
    }
}
