package com.sonrisa.alerts.web;

import com.sonrisa.alerts.config.SecurityConfig;
import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * @WebMvcTest exercises real Spring MVC routing/binding/redirects, and -
 * since @WebMvcTest doesn't auto-load arbitrary @Configuration classes -
 * @Import(SecurityConfig.class) pulls in the REAL security setup (not a
 * generic Spring Boot Test default), so HTTP Basic auth against the real
 * UserDetailsService is exercised end-to-end. Repositories are @MockBean
 * (interfaces, unaffected by the T-10 Mockito/JDK24 concrete-class issue).
 */
@WebMvcTest(RuleController.class)
@Import(SecurityConfig.class)
class RuleControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    UserRepository userRepository;

    @MockBean
    AlertRuleRepository alertRuleRepository;

    @MockBean
    ChannelConfigRepository channelConfigRepository;

    private static final AtomicLong NEXT_USER_ID = new AtomicLong(1);

    private User user(String email) {
        User user = new User("Demo User", email, false);
        // AlertRule/ChannelConfig ownership is compared by id (avoids forcing a
        // lazy User proxy load in production); id is otherwise only set by JPA
        // on persist, so tests need to fake a real, distinct one per user.
        ReflectionTestUtils.setField(user, "id", NEXT_USER_ID.getAndIncrement());
        return user;
    }

    private HttpHeaders basicAuth(String email) {
        String credentials = email + ":" + SecurityConfig.STATIC_PASSWORD;
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION,
                "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)));
        return headers;
    }

    @Test
    void unauthenticatedAccessToRulesIsRejected() throws Exception {
        mockMvc.perform(get("/rules"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void showRulesRendersTheRulesViewWithUserRulesAndChannels() throws Exception {
        User user = user("demo@sonrisa.local");
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(user));
        given(alertRuleRepository.findByUser(user)).willReturn(List.of());
        given(channelConfigRepository.findByUser(user)).willReturn(List.of());

        mockMvc.perform(get("/rules").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().isOk())
                .andExpect(view().name("rules"))
                .andExpect(model().attribute("user", user));
    }

    @Test
    void createRuleWithValidMagnitudePersistsAndRedirects() throws Exception {
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(user("demo@sonrisa.local")));

        mockMvc.perform(post("/rules").headers(basicAuth("demo@sonrisa.local")).param("minMagnitude", "4.5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(alertRuleRepository).save(any());
    }

    @Test
    void createRuleWithNonNumericMagnitudeRejectsWithoutPersisting() throws Exception {
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(user("demo@sonrisa.local")));

        mockMvc.perform(post("/rules").headers(basicAuth("demo@sonrisa.local")).param("minMagnitude", "not-a-number"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"))
                .andExpect(flash().attributeExists("error"));

        verify(alertRuleRepository, never()).save(any());
    }

    @Test
    void createChannelConfigWithInvalidSlackUrlRejectsWithoutPersisting() throws Exception {
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(user("demo@sonrisa.local")));

        mockMvc.perform(post("/channel-configs").headers(basicAuth("demo@sonrisa.local"))
                        .param("channelType", "slack")
                        .param("value", "not-a-url"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        verify(channelConfigRepository, never()).save(any());
    }

    @Test
    void createChannelConfigWithValidSlackUrlPersists() throws Exception {
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(user("demo@sonrisa.local")));

        mockMvc.perform(post("/channel-configs").headers(basicAuth("demo@sonrisa.local"))
                        .param("channelType", "slack")
                        .param("value", "https://hooks.slack.com/services/x"))
                .andExpect(status().is3xxRedirection());

        verify(channelConfigRepository).save(any());
    }

    @Test
    void createChannelConfigWithInvalidEmailRejectsWithoutPersisting() throws Exception {
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(user("demo@sonrisa.local")));

        mockMvc.perform(post("/channel-configs").headers(basicAuth("demo@sonrisa.local"))
                        .param("channelType", "email")
                        .param("value", "not-an-email"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        verify(channelConfigRepository, never()).save(any());
    }

    @Test
    void toggleRuleFlipsActiveFlagAndSavesWhenOwnedByCurrentUser() throws Exception {
        User owner = user("demo@sonrisa.local");
        AlertRule rule = new AlertRule(owner, "earthquake", Map.of("minMagnitude", 1.0));
        assertThat(rule.isActive()).isTrue();
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(owner));
        given(alertRuleRepository.findById(1L)).willReturn(Optional.of(rule));

        mockMvc.perform(post("/rules/1/toggle").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().is3xxRedirection());

        assertThat(rule.isActive()).isFalse();
        verify(alertRuleRepository).save(rule);
    }

    @Test
    void toggleRuleOwnedBySomeoneElseDoesNothing() throws Exception {
        User owner = user("owner@sonrisa.local");
        User attacker = user("attacker@sonrisa.local");
        AlertRule rule = new AlertRule(owner, "earthquake", Map.of("minMagnitude", 1.0));
        given(userRepository.findByEmail("attacker@sonrisa.local")).willReturn(Optional.of(attacker));
        given(alertRuleRepository.findById(1L)).willReturn(Optional.of(rule));

        mockMvc.perform(post("/rules/1/toggle").headers(basicAuth("attacker@sonrisa.local")))
                .andExpect(status().is3xxRedirection());

        assertThat(rule.isActive()).isTrue(); // untouched
        verify(alertRuleRepository, never()).save(any());
    }

    @Test
    void deleteRuleCallsRepositoryDeleteWhenOwnedByCurrentUser() throws Exception {
        User owner = user("demo@sonrisa.local");
        AlertRule rule = new AlertRule(owner, "earthquake", Map.of("minMagnitude", 1.0));
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(owner));
        given(alertRuleRepository.findById(1L)).willReturn(Optional.of(rule));

        mockMvc.perform(post("/rules/1/delete").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().is3xxRedirection());

        verify(alertRuleRepository).delete(rule);
    }

    @Test
    void deleteRuleOwnedBySomeoneElseDoesNothing() throws Exception {
        User owner = user("owner@sonrisa.local");
        User attacker = user("attacker@sonrisa.local");
        AlertRule rule = new AlertRule(owner, "earthquake", Map.of("minMagnitude", 1.0));
        given(userRepository.findByEmail("attacker@sonrisa.local")).willReturn(Optional.of(attacker));
        given(alertRuleRepository.findById(1L)).willReturn(Optional.of(rule));

        mockMvc.perform(post("/rules/1/delete").headers(basicAuth("attacker@sonrisa.local")))
                .andExpect(status().is3xxRedirection());

        verify(alertRuleRepository, never()).delete(any());
    }

    @Test
    void deleteChannelConfigCallsRepositoryDeleteWhenOwnedByCurrentUser() throws Exception {
        User owner = user("demo@sonrisa.local");
        com.sonrisa.alerts.domain.ChannelConfig config =
                new com.sonrisa.alerts.domain.ChannelConfig(owner, "slack", Map.of("webhookUrl", "https://example.invalid"));
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(owner));
        given(channelConfigRepository.findById(1L)).willReturn(Optional.of(config));

        mockMvc.perform(post("/channel-configs/1/delete").headers(basicAuth("demo@sonrisa.local")))
                .andExpect(status().is3xxRedirection());

        verify(channelConfigRepository).delete(config);
    }
}
