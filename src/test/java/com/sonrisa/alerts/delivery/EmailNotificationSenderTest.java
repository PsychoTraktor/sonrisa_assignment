package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * JavaMailSender is an interface, so this mocks fine regardless of the
 * Mockito/JDK24 concrete-class limitation hit in T-10. The real "a message
 * actually lands in Mailpit" proof is manual, against the real
 * docker-compose Mailpit - see docs/ai-log.md.
 */
@ExtendWith(MockitoExtension.class)
class EmailNotificationSenderTest {

    @Mock
    JavaMailSender mailSender;

    private EmailNotificationSender sender;

    @BeforeEach
    void setUp() {
        // Mockito injects @Mock fields after instance construction, so
        // "sender" must be built here, not as a field initializer.
        sender = new EmailNotificationSender(mailSender, "alerts@sonrisa.local");
    }

    @Test
    void sendBuildsExpectedMessageAndReturnsSuccess() {
        DeliveryResult result = sender.send(samplePayload(), emailConfig("demo@sonrisa.local"));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage sent = captor.getValue();
        assertThat(sent.getFrom()).isEqualTo("alerts@sonrisa.local");
        assertThat(sent.getTo()).containsExactly("demo@sonrisa.local");
        assertThat(sent.getSubject()).isEqualTo("Example Title");
        assertThat(sent.getText()).isEqualTo("Example body text");
        assertThat(result.success()).isTrue();
    }

    @Test
    void mailExceptionYieldsFailureResultNotAnUncaughtException() {
        doThrow(new MailSendException("smtp connection refused")).when(mailSender).send(any(SimpleMailMessage.class));

        DeliveryResult result = sender.send(samplePayload(), emailConfig("demo@sonrisa.local"));

        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();
    }

    @Test
    void mailExceptionMessageIsNeverPassedThroughRawEvenIfItLooksSensitive() {
        // docs/03-tasks.md T-22: 02-plan.md §8 treats the recipient address as
        // part of the channel "secret," same as a webhook URL. Confirms the
        // sanitization is unconditional, not just true for the exception
        // messages actually observed in practice - a MailException's message
        // is never passed through regardless of what it happens to say.
        String secretLookingAddress = "super-secret-recipient@sonrisa.local";
        doThrow(new MailSendException("Failed messages: " + secretLookingAddress))
                .when(mailSender).send(any(SimpleMailMessage.class));

        DeliveryResult result = sender.send(samplePayload(), emailConfig(secretLookingAddress));

        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();
        assertThat(result.error()).doesNotContain(secretLookingAddress);
    }

    @Test
    void missingAddressYieldsFailureResultWithoutCallingMailSender() {
        DeliveryResult result = sender.send(samplePayload(), emailConfig(""));

        assertThat(result.success()).isFalse();
        assertThat(result.error()).contains("address");
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    private NotificationPayload samplePayload() {
        User user = new User("Demo User", "demo@sonrisa.local", false);
        AlertRule rule = new AlertRule(user, "earthquake", Map.of("minMagnitude", 1.0));
        Event event = new Event("usgs", "us1", "earthquake", Map.of("magnitude", 4.2), Instant.now());
        return new NotificationPayload("Example Title", "Example body text", event, rule, user);
    }

    private ChannelConfig emailConfig(String address) {
        User user = new User("Demo User", "demo@sonrisa.local", false);
        return new ChannelConfig(user, "email", Map.of("address", address));
    }
}
