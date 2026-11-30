package com.sonrisa.alerts.domain;

/** Mirrors the DB CHECK constraint on delivery_attempts.status - a fixed internal state machine. */
public enum DeliveryStatus {
    SUCCESS,
    FAILURE
}
