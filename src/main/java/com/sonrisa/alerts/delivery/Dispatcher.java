package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.DeliveryAttempt;
import com.sonrisa.alerts.domain.DeliveryStatus;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.domain.NotificationStatus;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.DeliveryAttemptRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Resolves a pending Notification's user's active channel configs, sends
 * via the matching NotificationSender, records one DeliveryAttempt per
 * channel, and updates the Notification's status - see 02-plan.md §2/§4.
 * Loops over every active channel config for the user (not just one) -
 * today that's always exactly one (T-04's seed data), but this is already
 * T-12's eventual multi-channel behavior, not a restriction to lift later.
 */
@Component
public class Dispatcher {

    private static final Logger log = LoggerFactory.getLogger(Dispatcher.class);

    private final ChannelConfigRepository channelConfigRepository;
    private final NotificationRepository notificationRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final Map<String, NotificationSender> sendersByType;

    public Dispatcher(ChannelConfigRepository channelConfigRepository,
                       NotificationRepository notificationRepository,
                       DeliveryAttemptRepository deliveryAttemptRepository,
                       List<NotificationSender> senders) {
        this.channelConfigRepository = channelConfigRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryAttemptRepository = deliveryAttemptRepository;
        this.sendersByType = senders.stream().collect(Collectors.toMap(NotificationSender::type, s -> s));
    }

    public void dispatch(Notification notification) {
        List<ChannelConfig> channelConfigs =
                channelConfigRepository.findByUserAndActiveTrue(notification.getUser());

        boolean anySucceeded = false;
        for (ChannelConfig channelConfig : channelConfigs) {
            NotificationSender sender = sendersByType.get(channelConfig.getChannelType());
            if (sender == null) {
                // A channel_type with no registered sender (misconfigured, or a
                // channel added to the DB before its NotificationSender bean
                // existed) - skip it rather than fail the whole dispatch.
                log.warn("No NotificationSender registered for channel_type '{}' (channel_config {}); skipping",
                        channelConfig.getChannelType(), channelConfig.getId());
                continue;
            }

            DeliveryResult result;
            try {
                result = sender.send(buildPayload(notification), channelConfig);
            } catch (Exception e) {
                // NotificationSender implementations are contracted to never throw
                // (always return a DeliveryResult) - but one buggy or future
                // implementation violating that must still not take down the rest
                // of this dispatch. No retry: this is the one and only attempt
                // for this channel, recorded as a failure like any other.
                //
                // Deliberately never logs/stores e.getMessage(): unlike
                // SlackNotificationSender/EmailNotificationSender, which know their
                // own exception types well enough to sanitize them (see T-22),
                // Dispatcher has no way to know whether an arbitrary future
                // sender's exception message embeds that channel's secret. The
                // stack trace (useful for debugging) still goes to the log; only
                // the message text is withheld.
                log.error("NotificationSender '{}' threw unexpectedly for channel_config {}",
                        channelConfig.getChannelType(), channelConfig.getId(), e);
                result = DeliveryResult.failure("Unexpected error: " + e.getClass().getSimpleName());
            }
            DeliveryStatus status = result.success() ? DeliveryStatus.SUCCESS : DeliveryStatus.FAILURE;
            deliveryAttemptRepository.save(new DeliveryAttempt(notification, channelConfig, status, result.error()));

            anySucceeded = anySucceeded || result.success();
        }

        notification.setStatus(anySucceeded ? NotificationStatus.SENT : NotificationStatus.FAILED);
        notificationRepository.save(notification);
    }

    private NotificationPayload buildPayload(Notification notification) {
        Event event = notification.getEvent();
        String title = "New " + event.getCategory() + " alert";
        String body = event.getPayload().entrySet().stream()
                .map(entry -> entry.getKey() + ": " + entry.getValue())
                .collect(Collectors.joining("\n"));
        return new NotificationPayload(title, body, event, notification.getAlertRule(), notification.getUser());
    }
}
