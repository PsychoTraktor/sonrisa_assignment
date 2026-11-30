package com.sonrisa.alerts.web;

import com.sonrisa.alerts.config.SecurityConfig;
import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.DeliveryAttempt;
import com.sonrisa.alerts.domain.DeliveryStatus;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.DeliveryAttemptRepository;
import com.sonrisa.alerts.repository.EventRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * @Import(SecurityConfig.class) exercises the real authorization rule
 * (/admin/** -> ROLE_ADMIN), not a generic Spring Boot Test default - see
 * RuleControllerTest for why this is needed with @WebMvcTest.
 */
@WebMvcTest(AdminController.class)
@Import(SecurityConfig.class)
class AdminControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    UserRepository userRepository;

    @MockBean
    EventRepository eventRepository;

    @MockBean
    NotificationRepository notificationRepository;

    @MockBean
    DeliveryAttemptRepository deliveryAttemptRepository;

    @MockBean
    AlertRuleRepository alertRuleRepository;

    @MockBean
    ChannelConfigRepository channelConfigRepository;

    private HttpHeaders basicAuth(String email) {
        String credentials = email + ":" + SecurityConfig.STATIC_PASSWORD;
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION,
                "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)));
        return headers;
    }

    @Test
    void unauthenticatedAccessIsRejected() throws Exception {
        mockMvc.perform(get("/admin/events"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdminUserGetsNoAccess() throws Exception {
        User regularUser = new User("Demo User", "demo@sonrisa.local", false);
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(regularUser));

        mockMvc.perform(get("/admin/events").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminUserSeesRecentEventsWithNotificationCounts() throws Exception {
        User admin = new User("Demo Admin", "admin@sonrisa.local", true);
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.of(admin));

        Event event = new Event("usgs", "us1", "earthquake", Map.of("magnitude", 4.2), Instant.now());
        given(eventRepository.findTop50ByOrderByIngestedAtDesc()).willReturn(List.of(event));
        given(notificationRepository.countByEvent(event)).willReturn(2L);

        mockMvc.perform(get("/admin/events").headers(basicAuth("admin@sonrisa.local")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin-events"))
                .andExpect(model().attribute("events", List.of(event)));
    }

    @Test
    void unauthenticatedAccessToDeliveriesIsRejected() throws Exception {
        mockMvc.perform(get("/admin/deliveries"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdminUserGetsNoAccessToDeliveries() throws Exception {
        User regularUser = new User("Demo User", "demo@sonrisa.local", false);
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(regularUser));

        mockMvc.perform(get("/admin/deliveries").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminSeesSuccessfulAndFailedAttemptsWithCorrectDetail() throws Exception {
        User admin = new User("Demo Admin", "admin@sonrisa.local", true);
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.of(admin));

        User owner = new User("Demo User", "demo@sonrisa.local", false);
        Event event = new Event("usgs", "us1", "earthquake", Map.of("magnitude", 4.2), Instant.now());
        AlertRule rule = new AlertRule(owner, "earthquake", Map.of("minMagnitude", 1.0));
        Notification notification = new Notification(rule, event, owner);
        ChannelConfig slackConfig = new ChannelConfig(owner, "slack", Map.of("webhookUrl", "https://example.invalid"));
        ChannelConfig emailConfig = new ChannelConfig(owner, "email", Map.of("address", "demo@sonrisa.local"));

        DeliveryAttempt failedAttempt =
                new DeliveryAttempt(notification, slackConfig, DeliveryStatus.FAILURE, "webhook returned 500");
        DeliveryAttempt succeededAttempt =
                new DeliveryAttempt(notification, emailConfig, DeliveryStatus.SUCCESS, null);

        given(deliveryAttemptRepository.findRecentWithDetails(any(Pageable.class)))
                .willReturn(List.of(failedAttempt, succeededAttempt));

        mockMvc.perform(get("/admin/deliveries").headers(basicAuth("admin@sonrisa.local")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin-deliveries"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("webhook returned 500")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slack")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("email")))
                .andExpect(model().attribute("attempts", List.of(failedAttempt, succeededAttempt)));
    }

    @Test
    void unauthenticatedAccessToUsersIsRejected() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdminUserGetsNoAccessToUsers() throws Exception {
        User regularUser = new User("Demo User", "demo@sonrisa.local", false);
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(regularUser));

        mockMvc.perform(get("/admin/users").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminSeesUsersRuleSummariesAndChannelTypesButNeverTheRawSecret() throws Exception {
        User admin = new User("Demo Admin", "admin@sonrisa.local", true);
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.of(admin));

        User owner = new User("Demo User", "demo@sonrisa.local", false);
        ReflectionTestUtils.setField(owner, "id", 1L);
        AlertRule rule = new AlertRule(owner, "earthquake", Map.of("minMagnitude", 1.0));
        String secretWebhookUrl = "https://hooks.slack.com/services/TOP/SECRET/VALUE";
        ChannelConfig slackConfig = new ChannelConfig(owner, "slack", Map.of("webhookUrl", secretWebhookUrl));

        given(userRepository.findAll()).willReturn(List.of(owner));
        given(alertRuleRepository.findByUser(owner)).willReturn(List.of(rule));
        given(channelConfigRepository.findByUser(owner)).willReturn(List.of(slackConfig));

        mockMvc.perform(get("/admin/users").headers(basicAuth("admin@sonrisa.local")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin-users"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("demo@sonrisa.local")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("earthquake")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slack")))
                // the actual acceptance criterion: the raw secret must never appear
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(secretWebhookUrl))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("webhookUrl"))));
    }
}
