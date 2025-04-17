CREATE TABLE IF NOT EXISTS jpy_default_holding_limit_tracking_activity (
    id                        SERIAL                    PRIMARY KEY,
    user_profile_id           BIGINT                    NOT NULL,

    started_at                TIMESTAMP WITH TIME ZONE  NOT NULL,
    started_by_transaction_id BIGINT,
    started_by_step_id        BIGINT,

    stopped_at                TIMESTAMP WITH TIME ZONE,
    stop_reason               VARCHAR(255),
    notification_sent_at      TIMESTAMP WITH TIME ZONE,

    created_at                TIMESTAMP WITH TIME ZONE       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                TIMESTAMP WITH TIME ZONE       NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_user_profile_id ON jpy_default_holding_limit_tracking_activity (user_profile_id);
