CREATE TABLE IF NOT EXISTS hold_limit_breach (
    id                  BIGSERIAL PRIMARY KEY,
    profile_id          BIGINT                   NOT NULL,
    user_id             BIGINT                   NOT NULL,
    breach_amount       NUMERIC(19, 4),
    breach_currency     VARCHAR(3),
    limit_amount        NUMERIC(19, 4),
    limit_currency      VARCHAR(3),
    triggered_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    deadline            TIMESTAMP WITH TIME ZONE,
    country             VARCHAR(3)               NOT NULL,
    profile_type        VARCHAR(50)              NOT NULL,
    trigger_type        VARCHAR(50)              NOT NULL,
    source_transfer_id      BIGINT,
    source_balance_id       BIGINT,
    source_balance_group_id BIGINT,
    closed_at               TIMESTAMP WITH TIME ZONE,
    closing_reason      VARCHAR(50),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version             BIGINT                   NOT NULL DEFAULT 0
);

CREATE INDEX idx_hold_limit_breach_profile_id ON hold_limit_breach (profile_id);