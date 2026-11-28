package vn.aiot.biochar.modules.tv5;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Service
public class Tv5NotificationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(Tv5NotificationService.class);

    private final String token;
    private final String chatId;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    public Tv5NotificationService(
            @Value("${tv5.telegram-token:}") String token,
            @Value("${tv5.telegram-chat:}") String chatId,
            JsonMapper jsonMapper) {
        this.token = token;
        this.chatId = chatId;
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        if (token.isBlank() != chatId.isBlank()) {
            throw new IllegalStateException("TV5 Telegram requires both TV5_TELEGRAM_TOKEN and TV5_TELEGRAM_CHAT.");
        }
    }

    public void notifyAlerts(List<Map<String, Object>> alerts) {
        if (token.isBlank()) {
            return;
        }
        for (Map<String, Object> alert : alerts) {
            String alertId = String.valueOf(alert.get("alert_id"));
            String message = "[" + alert.get("severity") + "] " + alert.get("message");
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.telegram.org/bot" + token + "/sendMessage"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(
                                Map.of("chat_id", chatId, "text", message))))
                        .build();
                HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    LOGGER.error("TV5 Telegram notification returned HTTP {} for alert {}",
                            response.statusCode(), alertId);
                }
            } catch (IOException | JacksonException exception) {
                LOGGER.error("TV5 Telegram notification failed for alert {}", alertId, exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                LOGGER.error("TV5 Telegram notification interrupted for alert {}", alertId, exception);
                return;
            }
        }
    }
}
