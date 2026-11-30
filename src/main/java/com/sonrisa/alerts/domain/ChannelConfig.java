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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "channel_configs")
public class ChannelConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * Open-ended on purpose: a new channel (e.g. "teams") needs a new
     * NotificationSender bean, not a schema migration - see 02-plan.md §4.
     */
    @Column(name = "channel_type", nullable = false)
    private String channelType;

    /** Channel-specific secret config (webhook URL, email address, ...), stored as jsonb. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> config = new HashMap<>();

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected ChannelConfig() {
        // JPA
    }

    public ChannelConfig(User user, String channelType, Map<String, Object> config) {
        this.user = user;
        this.channelType = channelType;
        this.config = config;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getChannelType() {
        return channelType;
    }

    public void setChannelType(String channelType) {
        this.channelType = channelType;
    }

    public Map<String, Object> getConfig() {
        return config;
    }

    public void setConfig(Map<String, Object> config) {
        this.config = config;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
