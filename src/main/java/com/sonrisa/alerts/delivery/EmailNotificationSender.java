package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.ChannelConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends via Spring Mail (SMTP) - Mailpit locally/in the demo, per
 * application.yml's spring.mail.host/port. See 02-plan.md §4. Registered
 * as a bean like SlackNotificationSender; Dispatcher resolves either by
 * channel_type with no change to Dispatcher itself.
 */
@Component
public class EmailNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationSender.class);
    static final String TYPE = "email";

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public EmailNotificationSender(JavaMailSender mailSender,
                                    @Value("${alerts.mail.from:alerts@sonrisa.local}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public DeliveryResult send(NotificationPayload payload, ChannelConfig config) {
        Object address = config.getConfig().get("address");
        if (address == null || address.toString().isBlank()) {
            return DeliveryResult.failure("No address configured for this Email channel");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(address.toString());
        message.setSubject(payload.title());
        message.setText(payload.body());

        try {
            mailSender.send(message);
            return DeliveryResult.ok();
        } catch (MailException e) {
            log.warn("Email delivery failed: {}", e.getMessage());
            return DeliveryResult.failure(e.getMessage());
        }
    }
}
