package com.sonrisa.alerts.seed;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Covers docs/04-review.md finding H1: seeding must be idempotent
 * per-piece (user, rule, channel), not just gated on the user's
 * existence, so a process that died mid-seed self-heals on the next run
 * instead of permanently skipping the rest.
 */
@ExtendWith(MockitoExtension.class)
class DemoDataSeederTest {

    @Mock
    UserRepository userRepository;

    @Mock
    AlertRuleRepository alertRuleRepository;

    @Mock
    ChannelConfigRepository channelConfigRepository;

    private DemoDataSeeder seeder(String webhookUrl) {
        return new DemoDataSeeder(userRepository, alertRuleRepository, channelConfigRepository, webhookUrl);
    }

    @Test
    void freshDatabaseSeedsUserRuleChannelAndAdminExactlyOnce() {
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.empty());
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.empty());
        User savedUser = new User("Demo User", "demo@sonrisa.local", false);
        given(userRepository.save(any(User.class))).willReturn(savedUser);
        given(alertRuleRepository.findByUser(savedUser)).willReturn(List.of());
        given(channelConfigRepository.findByUser(savedUser)).willReturn(List.of());

        seeder("").run();

        verify(userRepository).save(org.mockito.ArgumentMatchers.argThat(u -> "demo@sonrisa.local".equals(u.getEmail())));
        verify(userRepository).save(org.mockito.ArgumentMatchers.argThat(u -> "admin@sonrisa.local".equals(u.getEmail())));
        verify(alertRuleRepository).save(any(AlertRule.class));
        verify(channelConfigRepository).save(any(ChannelConfig.class));
    }

    @Test
    void secondRunOnFullySeededDatabaseIsANoOp() {
        User demoUser = new User("Demo User", "demo@sonrisa.local", false);
        User adminUser = new User("Demo Admin", "admin@sonrisa.local", true);
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(demoUser));
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.of(adminUser));
        given(alertRuleRepository.findByUser(demoUser))
                .willReturn(List.of(new AlertRule(demoUser, "earthquake", java.util.Map.of("minMagnitude", 1.0))));
        given(channelConfigRepository.findByUser(demoUser))
                .willReturn(List.of(new ChannelConfig(demoUser, "slack", java.util.Map.of("webhookUrl", "x"))));

        seeder("").run();

        verify(userRepository, never()).save(any());
        verify(alertRuleRepository, never()).save(any());
        verify(channelConfigRepository, never()).save(any());
    }

    @Test
    void userExistingWithNoRuleOrChannelSelfHealsWithoutRecreatingTheUser() {
        // Simulates exactly the scenario in docs/04-review.md H1: a prior run
        // saved the user, then the process died before the rule/channel saves.
        User demoUser = new User("Demo User", "demo@sonrisa.local", false);
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(demoUser));
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.of(
                new User("Demo Admin", "admin@sonrisa.local", true)));
        given(alertRuleRepository.findByUser(demoUser)).willReturn(List.of());
        given(channelConfigRepository.findByUser(demoUser)).willReturn(List.of());

        seeder("").run();

        verify(userRepository, never()).save(any()); // the existing user is not touched/recreated
        verify(alertRuleRepository).save(any(AlertRule.class)); // but the missing rule...
        verify(channelConfigRepository).save(any(ChannelConfig.class)); // ...and channel are both repaired
    }

    @Test
    void userAndRuleExistingWithNoChannelOnlyRepairsTheChannel() {
        // The other half of a partial-crash window: user + rule saved, channel wasn't.
        User demoUser = new User("Demo User", "demo@sonrisa.local", false);
        given(userRepository.findByEmail("demo@sonrisa.local")).willReturn(Optional.of(demoUser));
        given(userRepository.findByEmail("admin@sonrisa.local")).willReturn(Optional.of(
                new User("Demo Admin", "admin@sonrisa.local", true)));
        given(alertRuleRepository.findByUser(demoUser))
                .willReturn(List.of(new AlertRule(demoUser, "earthquake", java.util.Map.of("minMagnitude", 1.0))));
        given(channelConfigRepository.findByUser(demoUser)).willReturn(List.of());

        seeder("").run();

        verify(userRepository, never()).save(any());
        verify(alertRuleRepository, never()).save(any());
        verify(channelConfigRepository).save(any(ChannelConfig.class));
    }
}
