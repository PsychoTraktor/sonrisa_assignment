package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.ChannelConfig;

/**
 * One delivery channel. Email and Slack get their own implementations
 * behind this contract - adding a new channel means implementing this
 * interface and registering it as a bean, not touching the Dispatcher
 * (T-09) or Matcher (T-07). See 02-plan.md §4.
 */
public interface NotificationSender {

    /** Matches channel_configs.channel_type, e.g. "slack" or "email". */
    String type();

    /** Must never throw - failures are reported via DeliveryResult, not exceptions. */
    DeliveryResult send(NotificationPayload payload, ChannelConfig config);
}
