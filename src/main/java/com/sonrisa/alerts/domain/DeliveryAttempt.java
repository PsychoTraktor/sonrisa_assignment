package com.sonrisa.alerts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "delivery_attempts")
public class DeliveryAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false)
    private Notification notification;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "channel_config_id", nullable = false)
    private ChannelConfig channelConfig;

    @CreationTimestamp
    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    // Converted via DeliveryStatusConverter (autoApply) - no @Enumerated here, see Notification.status.
    @Column(nullable = false)
    private DeliveryStatus status;

    @Column(name = "error_message")
    private String errorMessage;

    protected DeliveryAttempt() {
        // JPA
    }

    public DeliveryAttempt(Notification notification, ChannelConfig channelConfig, DeliveryStatus status, String errorMessage) {
        this.notification = notification;
        this.channelConfig = channelConfig;
        this.status = status;
        this.errorMessage = errorMessage;
    }

    public Long getId() {
        return id;
    }

    public Notification getNotification() {
        return notification;
    }

    public ChannelConfig getChannelConfig() {
        return channelConfig;
    }

    public Instant getAttemptedAt() {
        return attemptedAt;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
