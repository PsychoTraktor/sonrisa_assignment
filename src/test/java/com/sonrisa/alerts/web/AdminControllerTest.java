package com.sonrisa.alerts.web;

import com.sonrisa.alerts.config.SecurityConfig;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.EventRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
}
