package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.DeliveryAttempt;
import com.sonrisa.alerts.domain.DeliveryStatus;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.domain.NotificationStatus;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.DeliveryAttemptRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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

/**
 * Dispatcher isn't wired to any scheduler yet (that's T-10), so it can't be
 * exercised against real Postgres on its own - verified here with mocked
 * repositories; the real persisted end-to-end behavior gets proven at T-10
 * when the full pipeline is run for real. See docs/ai-log.md.
 */
@ExtendWith(MockitoExtension.class)
class DispatcherTest {

    @Mock
    ChannelConfigRepository channelConfigRepository;

    @Mock
    NotificationRepository notificationRepository;

    @Mock
    DeliveryAttemptRepository deliveryAttemptRepository;

    private User user() {
        return new User("Demo User", "demo@sonrisa.local", false);
    }

    private Notification notification(User user) {
        AlertRule rule = new AlertRule(user, "earthquake", Map.of("minMagnitude", 1.0));
        Event event = new Event("usgs", "us1", "earthquake", Map.of("magnitude", 4.2), Instant.now());
        return new Notification(rule, event, user);
    }

    private ChannelConfig slackConfig(User user) {
        return new ChannelConfig(user, "slack", Map.of("webhookUrl", "http://example.invalid/webhook"));
    }

    @Test
    void successfulSendRecordsSuccessAttemptAndMarksNotificationSent() {
        User user = user();
        Notification notification = notification(user);
        ChannelConfig config = slackConfig(user);

        NotificationSender slackSender = stubSender("slack", DeliveryResult.ok());
        Dispatcher dispatcher = new Dispatcher(
                channelConfigRepository, notificationRepository, deliveryAttemptRepository, List.of(slackSender));

        given(channelConfigRepository.findByUserAndActiveTrue(user)).willReturn(List.of(config));

        dispatcher.dispatch(notification);

        ArgumentCaptor<DeliveryAttempt> attemptCaptor = ArgumentCaptor.forClass(DeliveryAttempt.class);
        verify(deliveryAttemptRepository).save(attemptCaptor.capture());
        assertThat(attemptCaptor.getValue().getStatus()).isEqualTo(DeliveryStatus.SUCCESS);
        assertThat(attemptCaptor.getValue().getErrorMessage()).isNull();

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.SENT);
        verify(notificationRepository).save(notification);
    }

    @Test
    void failedSendRecordsFailureAttemptWithErrorAndMarksNotificationFailed() {
        User user = user();
        Notification notification = notification(user);
        ChannelConfig config = slackConfig(user);

        NotificationSender slackSender = stubSender("slack", DeliveryResult.failure("webhook returned 500"));
        Dispatcher dispatcher = new Dispatcher(
                channelConfigRepository, notificationRepository, deliveryAttemptRepository, List.of(slackSender));

        given(channelConfigRepository.findByUserAndActiveTrue(user)).willReturn(List.of(config));

        dispatcher.dispatch(notification);

        ArgumentCaptor<DeliveryAttempt> attemptCaptor = ArgumentCaptor.forClass(DeliveryAttempt.class);
        verify(deliveryAttemptRepository).save(attemptCaptor.capture());
        assertThat(attemptCaptor.getValue().getStatus()).isEqualTo(DeliveryStatus.FAILURE);
        assertThat(attemptCaptor.getValue().getErrorMessage()).isEqualTo("webhook returned 500");

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.FAILED);
        verify(notificationRepository).save(notification);
    }

    @Test
    void noActiveChannelConfigsMarksNotificationFailedWithoutAnyDeliveryAttempt() {
        User user = user();
        Notification notification = notification(user);

        Dispatcher dispatcher = new Dispatcher(
                channelConfigRepository, notificationRepository, deliveryAttemptRepository, List.of());

        given(channelConfigRepository.findByUserAndActiveTrue(user)).willReturn(List.of());

        dispatcher.dispatch(notification);

        verify(deliveryAttemptRepository, never()).save(any());
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.FAILED);
    }

    @Test
    void channelConfigWithNoRegisteredSenderIsSkippedButOthersStillDispatch() {
        User user = user();
        Notification notification = notification(user);
        ChannelConfig unregisteredConfig = new ChannelConfig(user, "sms", Map.of("phoneNumber", "+10000000000"));
        ChannelConfig slackConfig = slackConfig(user);

        NotificationSender slackSender = stubSender("slack", DeliveryResult.ok());
        Dispatcher dispatcher = new Dispatcher(
                channelConfigRepository, notificationRepository, deliveryAttemptRepository, List.of(slackSender));

        given(channelConfigRepository.findByUserAndActiveTrue(user))
                .willReturn(List.of(unregisteredConfig, slackConfig));

        dispatcher.dispatch(notification);

        ArgumentCaptor<DeliveryAttempt> attemptCaptor = ArgumentCaptor.forClass(DeliveryAttempt.class);
        verify(deliveryAttemptRepository).save(attemptCaptor.capture()); // only once - "sms" was skipped
        assertThat(attemptCaptor.getValue().getChannelConfig()).isSameAs(slackConfig);
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void twoActiveChannelsEachProduceAnIndependentDeliveryAttemptAndOneFailingDoesNotStopTheOther() {
        User user = user();
        Notification notification = notification(user);
        ChannelConfig slackConfig = slackConfig(user);
        ChannelConfig emailConfig = new ChannelConfig(user, "email", Map.of("address", "demo@sonrisa.local"));

        NotificationSender slackSender = stubSender("slack", DeliveryResult.failure("webhook returned 500"));
        NotificationSender emailSender = stubSender("email", DeliveryResult.ok());
        Dispatcher dispatcher = new Dispatcher(channelConfigRepository, notificationRepository,
                deliveryAttemptRepository, List.of(slackSender, emailSender));

        given(channelConfigRepository.findByUserAndActiveTrue(user)).willReturn(List.of(slackConfig, emailConfig));

        dispatcher.dispatch(notification);

        ArgumentCaptor<DeliveryAttempt> attemptCaptor = ArgumentCaptor.forClass(DeliveryAttempt.class);
        verify(deliveryAttemptRepository, org.mockito.Mockito.times(2)).save(attemptCaptor.capture());

        List<DeliveryAttempt> attempts = attemptCaptor.getAllValues();
        DeliveryAttempt slackAttempt = attempts.stream()
                .filter(a -> a.getChannelConfig() == slackConfig).findFirst().orElseThrow();
        DeliveryAttempt emailAttempt = attempts.stream()
                .filter(a -> a.getChannelConfig() == emailConfig).findFirst().orElseThrow();

        assertThat(slackAttempt.getStatus()).isEqualTo(DeliveryStatus.FAILURE);
        assertThat(slackAttempt.getErrorMessage()).isEqualTo("webhook returned 500");
        assertThat(emailAttempt.getStatus()).isEqualTo(DeliveryStatus.SUCCESS);
        assertThat(emailAttempt.getErrorMessage()).isNull();

        // One channel failing doesn't stop the notification from being SENT overall, since the other succeeded.
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void senderThrowingUnexpectedlyDoesNotPreventOtherChannelsOrEscapeDispatch() {
        User user = user();
        Notification notification = notification(user);
        ChannelConfig slackConfig = slackConfig(user);
        ChannelConfig emailConfig = new ChannelConfig(user, "email", Map.of("address", "demo@sonrisa.local"));

        // A NotificationSender is contracted to never throw - this simulates one
        // violating that contract, to prove Dispatcher doesn't just trust it.
        NotificationSender throwingSlackSender = new NotificationSender() {
            @Override
            public String type() {
                return "slack";
            }

            @Override
            public DeliveryResult send(NotificationPayload payload, ChannelConfig config) {
                // Deliberately includes something secret-looking, to prove (below)
                // that Dispatcher's catch-all never passes an arbitrary sender's
                // raw exception message through - see T-22.
                throw new RuntimeException("sender bug: forgot to catch secret-webhook-token-xyz");
            }
        };
        NotificationSender emailSender = stubSender("email", DeliveryResult.ok());
        Dispatcher dispatcher = new Dispatcher(channelConfigRepository, notificationRepository,
                deliveryAttemptRepository, List.of(throwingSlackSender, emailSender));

        given(channelConfigRepository.findByUserAndActiveTrue(user)).willReturn(List.of(slackConfig, emailConfig));

        dispatcher.dispatch(notification); // must not throw

        ArgumentCaptor<DeliveryAttempt> attemptCaptor = ArgumentCaptor.forClass(DeliveryAttempt.class);
        verify(deliveryAttemptRepository, org.mockito.Mockito.times(2)).save(attemptCaptor.capture());

        List<DeliveryAttempt> attempts = attemptCaptor.getAllValues();
        DeliveryAttempt slackAttempt = attempts.stream()
                .filter(a -> a.getChannelConfig() == slackConfig).findFirst().orElseThrow();
        DeliveryAttempt emailAttempt = attempts.stream()
                .filter(a -> a.getChannelConfig() == emailConfig).findFirst().orElseThrow();

        assertThat(slackAttempt.getStatus()).isEqualTo(DeliveryStatus.FAILURE);
        assertThat(slackAttempt.getErrorMessage()).contains("RuntimeException");
        assertThat(slackAttempt.getErrorMessage()).doesNotContain("secret-webhook-token-xyz");
        assertThat(emailAttempt.getStatus()).isEqualTo(DeliveryStatus.SUCCESS);

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.SENT);
        verify(notificationRepository).save(notification);
    }

    @Test
    void eachChannelIsAttemptedExactlyOnceNoRetryOnFailure() {
        User user = user();
        Notification notification = notification(user);
        ChannelConfig slackConfig = slackConfig(user);

        NotificationSender countingSlackSender = org.mockito.Mockito.mock(NotificationSender.class);
        given(countingSlackSender.type()).willReturn("slack");
        given(countingSlackSender.send(any(), any())).willReturn(DeliveryResult.failure("webhook returned 500"));

        Dispatcher dispatcher = new Dispatcher(channelConfigRepository, notificationRepository,
                deliveryAttemptRepository, List.of(countingSlackSender));
        given(channelConfigRepository.findByUserAndActiveTrue(user)).willReturn(List.of(slackConfig));

        dispatcher.dispatch(notification);

        verify(countingSlackSender, org.mockito.Mockito.times(1)).send(any(), any());
        verify(deliveryAttemptRepository, org.mockito.Mockito.times(1)).save(any());
    }

    private NotificationSender stubSender(String type, DeliveryResult result) {
        return new NotificationSender() {
            @Override
            public String type() {
                return type;
            }

            @Override
            public DeliveryResult send(NotificationPayload payload, ChannelConfig config) {
                return result;
            }
        };
    }
}
