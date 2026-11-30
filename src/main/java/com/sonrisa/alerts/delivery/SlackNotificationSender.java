package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.ChannelConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

/** Posts to a user-configured Slack incoming webhook. See 02-plan.md §4. */
@Component
public class SlackNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(SlackNotificationSender.class);
    static final String TYPE = "slack";

    private final RestClient restClient;

    public SlackNotificationSender(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.build();
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public DeliveryResult send(NotificationPayload payload, ChannelConfig config) {
        Object webhookUrl = config.getConfig().get("webhookUrl");
        if (webhookUrl == null || webhookUrl.toString().isBlank()) {
            return DeliveryResult.failure("No webhookUrl configured for this Slack channel");
        }

        try {
            restClient.post()
                    .uri(webhookUrl.toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("text", formatMessage(payload)))
                    .retrieve()
                    .toBodilessEntity();
            return DeliveryResult.ok();
        } catch (RestClientException e) {
            log.warn("Slack delivery failed: {}", e.getMessage());
            return DeliveryResult.failure(e.getMessage());
        }
    }

    private String formatMessage(NotificationPayload payload) {
        return "*" + payload.title() + "*\n" + payload.body();
    }
}
