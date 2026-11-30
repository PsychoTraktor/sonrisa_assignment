package com.sonrisa.alerts.delivery;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.User;

/** What a NotificationSender needs to compose a message - see 02-plan.md §4. */
public record NotificationPayload(
        String title,
        String body,
        Event event,
        AlertRule alertRule,
        User user
) {
}
