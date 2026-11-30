CREATE TABLE users (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(255) NOT NULL,
    email      VARCHAR(255) NOT NULL UNIQUE,
    is_admin   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE alert_rules (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT NOT NULL REFERENCES users (id),
    category   VARCHAR(50) NOT NULL,
    filters    JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_alert_rules_user_id ON alert_rules (user_id);

CREATE TABLE channel_configs (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      BIGINT NOT NULL REFERENCES users (id),
    channel_type VARCHAR(50) NOT NULL, -- open-ended by design: new channels add a value, not a migration
    config       JSONB NOT NULL,
    is_active    BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_channel_configs_user_id ON channel_configs (user_id);

CREATE TABLE events (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source      VARCHAR(50) NOT NULL,
    external_id VARCHAR(255) NOT NULL,
    category    VARCHAR(50) NOT NULL,
    payload     JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    ingested_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_events_source_external_id UNIQUE (source, external_id)
);

CREATE TABLE notifications (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    alert_rule_id BIGINT NOT NULL REFERENCES alert_rules (id),
    event_id      BIGINT NOT NULL REFERENCES events (id),
    user_id       BIGINT NOT NULL REFERENCES users (id),
    status        VARCHAR(20) NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'sent', 'failed')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notifications_alert_rule_id ON notifications (alert_rule_id);
CREATE INDEX idx_notifications_event_id ON notifications (event_id);
CREATE INDEX idx_notifications_user_id ON notifications (user_id);

CREATE TABLE delivery_attempts (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notification_id    BIGINT NOT NULL REFERENCES notifications (id),
    channel_config_id  BIGINT NOT NULL REFERENCES channel_configs (id),
    attempted_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    status             VARCHAR(20) NOT NULL CHECK (status IN ('success', 'failure')),
    error_message      TEXT
);

CREATE INDEX idx_delivery_attempts_notification_id ON delivery_attempts (notification_id);
