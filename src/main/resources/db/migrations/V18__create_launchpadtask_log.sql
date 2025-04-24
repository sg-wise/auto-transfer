CREATE TABLE IF NOT EXISTS launchpad_task
(
    id                     SERIAL    NOT NULL PRIMARY KEY,
    profile_id             BIGINT    NOT NULL,
    balance_reservation_id BIGINT,
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at              TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_launchpad_task ON launchpad_task (profile_id);
