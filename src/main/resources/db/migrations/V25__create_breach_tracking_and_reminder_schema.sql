-- 1. Hong Kong Activity Tracker
CREATE TABLE IF NOT EXISTS hkg_activity_tracker (
    profile_id              BIGINT                   PRIMARY KEY,
    last_activity_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    last_activity_type      VARCHAR(50)              NOT NULL,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_hkg_activity_last_activity ON hkg_activity_tracker(last_activity_at);

-- 2. Breach Warning State
CREATE TABLE IF NOT EXISTS breach_warning_state (
    id                      BIGSERIAL                PRIMARY KEY,
    profile_id              BIGINT                   NOT NULL,
    country                 VARCHAR(3)               NOT NULL,
    control_name            VARCHAR(50)              NOT NULL,

    status                  VARCHAR(20)              NOT NULL DEFAULT 'ACTIVE',
    notification_history    JSONB,
    next_warning_at         TIMESTAMP WITH TIME ZONE,

    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX idx_warning_active_unique
    ON breach_warning_state(profile_id, control_name, country)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_warning_next_warning
    ON breach_warning_state(country, control_name, next_warning_at)
    WHERE status = 'ACTIVE';

-- 3. Add control_name to existing hold_limit_breach table
ALTER TABLE hold_limit_breach
    ADD COLUMN control_name VARCHAR(50);

-- 4. Breach Reminder State
CREATE TABLE IF NOT EXISTS breach_reminder_state (
    id                      BIGSERIAL                PRIMARY KEY,
    hold_limit_breach_id    BIGINT                   NOT NULL UNIQUE,

    notification_history    JSONB,
    next_reminder_at        TIMESTAMP WITH TIME ZONE,

    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_reminder_next_reminder ON breach_reminder_state(next_reminder_at);
