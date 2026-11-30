package com.sonrisa.alerts.domain;

/** Mirrors the DB CHECK constraint on notifications.status - a fixed internal state machine. */
public enum NotificationStatus {
    PENDING,
    SENT,
    FAILED
}
