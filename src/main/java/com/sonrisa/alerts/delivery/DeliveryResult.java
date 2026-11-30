package com.sonrisa.alerts.delivery;

/** Outcome of one NotificationSender.send() call - never throws, always returns this. */
public record DeliveryResult(boolean success, String error) {

    public static DeliveryResult ok() {
        return new DeliveryResult(true, null);
    }

    public static DeliveryResult failure(String error) {
        return new DeliveryResult(false, error);
    }
}
