CREATE TABLE IF NOT EXISTS jpy_lad_unused_funds_tracking (
    id         SERIAL                   PRIMARY KEY,
    profile_id BIGINT                   NOT NULL,
    state      VARCHAR(50)              NOT NULL,

    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at  TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_jpy_lad_profile_id_open ON jpy_lad_unused_funds_tracking (profile_id) WHERE closed_at IS NULL;
