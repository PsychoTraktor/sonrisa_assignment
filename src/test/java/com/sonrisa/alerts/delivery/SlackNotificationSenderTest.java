package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.User;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Per 02-plan.md ADR-5: a plain embedded HTTP server (the JDK's own
 * com.sun.net.httpserver.HttpServer), not WireMock - no new test dependency.
 */
class SlackNotificationSenderTest {

    private HttpServer server;
    private int port;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        port = server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendPostsTheExpectedJsonPayloadAndReturnsSuccessOn200() throws Exception {
        AtomicReference<String> capturedContentType = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();
        server.createContext("/webhook", exchange -> {
            capturedContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "ok");
        });
        server.start();

        SlackNotificationSender sender = new SlackNotificationSender(RestClient.builder());
        DeliveryResult result = sender.send(samplePayload(), slackConfig(webhookUrl()));

        assertThat(result.success()).isTrue();
        assertThat(result.error()).isNull();
        assertThat(capturedContentType.get()).startsWith("application/json");
        assertThat(capturedBody.get())
                .contains("\"text\"")
                .contains("Example Title")
                .contains("Example body text");
    }

    @Test
    void nonSuccessResponseYieldsFailureResultNotAnUncaughtException() throws Exception {
        server.createContext("/webhook", exchange -> respond(exchange, 500, "server error"));
        server.start();

        SlackNotificationSender sender = new SlackNotificationSender(RestClient.builder());
        DeliveryResult result = sender.send(samplePayload(), slackConfig(webhookUrl()));

        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();
    }

    @Test
    void connectionFailureNeverLeaksTheWebhookUrlIntoTheResult() {
        // docs/03-tasks.md T-22: a connection-level failure (unreachable host, no
        // HTTP response at all) throws ResourceAccessException, whose own
        // getMessage() embeds the full request URL - which for a Slack webhook
        // IS the secret. Confirms the sanitized message is used instead.
        String secretPath = "/services/SUPER/SECRET/SLACKTOKEN";
        String unreachableWebhookUrl = "https://nonexistent-host-for-leak-check.invalid" + secretPath;

        SlackNotificationSender sender = new SlackNotificationSender(RestClient.builder());
        DeliveryResult result = sender.send(samplePayload(), slackConfig(unreachableWebhookUrl));

        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();
        assertThat(result.error()).doesNotContain(secretPath);
        assertThat(result.error()).doesNotContain(unreachableWebhookUrl);
    }

    @Test
    void missingWebhookUrlYieldsFailureResultWithoutCallingAnything() {
        server.start(); // no context registered - a real call here would fail anyway

        SlackNotificationSender sender = new SlackNotificationSender(RestClient.builder());
        DeliveryResult result = sender.send(samplePayload(), slackConfig(""));

        assertThat(result.success()).isFalse();
        assertThat(result.error()).contains("webhookUrl");
    }

    private void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private String webhookUrl() {
        return "http://localhost:" + port + "/webhook";
    }

    private NotificationPayload samplePayload() {
        User user = new User("Demo User", "demo@sonrisa.local", false);
        AlertRule rule = new AlertRule(user, "earthquake", Map.of("minMagnitude", 1.0));
        Event event = new Event("usgs", "us1", "earthquake", Map.of("magnitude", 4.2), Instant.now());
        return new NotificationPayload("Example Title", "Example body text", event, rule, user);
    }

    private ChannelConfig slackConfig(String webhookUrl) {
        User user = new User("Demo User", "demo@sonrisa.local", false);
        return new ChannelConfig(user, "slack", Map.of("webhookUrl", webhookUrl));
    }
}
