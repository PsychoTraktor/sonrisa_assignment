package com.sonrisa.alerts.matching;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MatcherTest {

    @Mock
    AlertRuleRepository alertRuleRepository;

    @Mock
    NotificationRepository notificationRepository;

    private Matcher matcherWith(AlertRuleRepository alertRuleRepository, NotificationRepository notificationRepository) {
        return new Matcher(alertRuleRepository, notificationRepository, List.of(new EarthquakeFilterEvaluator()));
    }

    private User user() {
        return new User("Demo User", "demo@sonrisa.local", false);
    }

    private Event earthquakeEvent(double magnitude) {
        return new Event("usgs", "us-1", "earthquake", Map.of("magnitude", magnitude), Instant.now());
    }

    private AlertRule rule(User user, double minMagnitude, boolean active) {
        AlertRule rule = new AlertRule(user, "earthquake", Map.of("minMagnitude", minMagnitude));
        rule.setActive(active);
        return rule;
    }

    @Test
    void matchingRuleProducesANotification() {
        User user = user();
        AlertRule rule = rule(user, 3.0, true);
        Event event = earthquakeEvent(4.2);

        given(alertRuleRepository.findByCategoryAndActiveTrue("earthquake")).willReturn(List.of(rule));
        given(notificationRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));

        List<Notification> result = matcherWith(alertRuleRepository, notificationRepository).match(event);

        assertThat(result).hasSize(1);
        Notification notification = result.get(0);
        assertThat(notification.getAlertRule()).isSameAs(rule);
        assertThat(notification.getEvent()).isSameAs(event);
        assertThat(notification.getUser()).isSameAs(user);
        verify(notificationRepository).save(any());
    }

    @Test
    void ruleBelowThresholdDoesNotMatch() {
        AlertRule rule = rule(user(), 5.0, true);
        Event event = earthquakeEvent(4.2); // below the 5.0 threshold

        given(alertRuleRepository.findByCategoryAndActiveTrue("earthquake")).willReturn(List.of(rule));

        List<Notification> result = matcherWith(alertRuleRepository, notificationRepository).match(event);

        assertThat(result).isEmpty();
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void inactiveRuleIsSkippedEvenIfReturnedByTheRepository() {
        AlertRule inactiveRule = rule(user(), 1.0, false); // would otherwise match - magnitude 4.2 >= 1.0
        Event event = earthquakeEvent(4.2);

        given(alertRuleRepository.findByCategoryAndActiveTrue("earthquake")).willReturn(List.of(inactiveRule));

        List<Notification> result = matcherWith(alertRuleRepository, notificationRepository).match(event);

        assertThat(result).isEmpty();
        verify(notificationRepository, never()).save(any());
    }
}
