CREATE TABLE IF NOT EXISTS breach_remediation (
    id                         BIGSERIAL PRIMARY KEY,
    hold_limit_breach_id                BIGINT                   NOT NULL,
    balance_reservation_idempotency_uuid UUID,
    balance_reservation_transaction_id   BIGINT,
    launchpad_task_id                   UUID,
    available_task_options     VARCHAR(255),
    status                     VARCHAR(50)              NOT NULL,
    remediation_started_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    remediation_completed_at   TIMESTAMP WITH TIME ZONE,
    deadline                   TIMESTAMP WITH TIME ZONE,
    last_notified_at           TIMESTAMP WITH TIME ZONE,
    notification_id            VARCHAR(255),
    created_at                 TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                 TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version                    BIGINT                   NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX idx_breach_remediation_hold_limit_breach_id_unique ON breach_remediation (hold_limit_breach_id);