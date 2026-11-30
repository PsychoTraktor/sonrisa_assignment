package com.sonrisa.alerts.web;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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
 * @WebMvcTest exercises real Spring MVC routing/binding/redirects, not
 * just RuleController's Java methods directly - the repositories are
 * @MockBean (interfaces, unaffected by the T-10 Mockito/JDK24 concrete
 * class issue; RuleController itself is never mocked here).
 */
@WebMvcTest(RuleController.class)
class RuleControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    UserRepository userRepository;

    @MockBean
    AlertRuleRepository alertRuleRepository;

    @MockBean
    ChannelConfigRepository channelConfigRepository;

    private User user() {
        return new User("Demo User", "demo@sonrisa.local", false);
    }

    @Test
    void showRulesRendersTheRulesViewWithUserRulesAndChannels() throws Exception {
        User user = user();
        given(userRepository.findAll()).willReturn(List.of(user));
        given(alertRuleRepository.findByUser(user)).willReturn(List.of());
        given(channelConfigRepository.findByUser(user)).willReturn(List.of());

        mockMvc.perform(get("/rules"))
                .andExpect(status().isOk())
                .andExpect(view().name("rules"))
                .andExpect(model().attribute("user", user));
    }

    @Test
    void createRuleWithValidMagnitudePersistsAndRedirects() throws Exception {
        given(userRepository.findAll()).willReturn(List.of(user()));

        mockMvc.perform(post("/rules").param("minMagnitude", "4.5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"));

        verify(alertRuleRepository).save(any());
    }

    @Test
    void createRuleWithNonNumericMagnitudeRejectsWithoutPersisting() throws Exception {
        given(userRepository.findAll()).willReturn(List.of(user()));

        mockMvc.perform(post("/rules").param("minMagnitude", "not-a-number"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/rules"))
                .andExpect(flash().attributeExists("error"));

        verify(alertRuleRepository, never()).save(any());
    }

    @Test
    void createChannelConfigWithInvalidSlackUrlRejectsWithoutPersisting() throws Exception {
        given(userRepository.findAll()).willReturn(List.of(user()));

        mockMvc.perform(post("/channel-configs")
                        .param("channelType", "slack")
                        .param("value", "not-a-url"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        verify(channelConfigRepository, never()).save(any());
    }

    @Test
    void createChannelConfigWithValidSlackUrlPersists() throws Exception {
        given(userRepository.findAll()).willReturn(List.of(user()));

        mockMvc.perform(post("/channel-configs")
                        .param("channelType", "slack")
                        .param("value", "https://hooks.slack.com/services/x"))
                .andExpect(status().is3xxRedirection());

        verify(channelConfigRepository).save(any());
    }

    @Test
    void createChannelConfigWithInvalidEmailRejectsWithoutPersisting() throws Exception {
        given(userRepository.findAll()).willReturn(List.of(user()));

        mockMvc.perform(post("/channel-configs")
                        .param("channelType", "email")
                        .param("value", "not-an-email"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));

        verify(channelConfigRepository, never()).save(any());
    }

    @Test
    void toggleRuleFlipsActiveFlagAndSaves() throws Exception {
        AlertRule rule = new AlertRule(user(), "earthquake", Map.of("minMagnitude", 1.0));
        assertThat(rule.isActive()).isTrue();
        given(alertRuleRepository.findById(1L)).willReturn(Optional.of(rule));

        mockMvc.perform(post("/rules/1/toggle"))
                .andExpect(status().is3xxRedirection());

        assertThat(rule.isActive()).isFalse();
        verify(alertRuleRepository).save(rule);
    }

    @Test
    void deleteRuleCallsRepositoryDelete() throws Exception {
        mockMvc.perform(post("/rules/1/delete"))
                .andExpect(status().is3xxRedirection());

        verify(alertRuleRepository).deleteById(1L);
    }

    @Test
    void deleteChannelConfigCallsRepositoryDelete() throws Exception {
        mockMvc.perform(post("/channel-configs/1/delete"))
                .andExpect(status().is3xxRedirection());

        verify(channelConfigRepository).deleteById(1L);
    }
}
