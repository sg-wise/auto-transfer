CREATE TABLE IF NOT EXISTS mca_deactivation_log
(
    id                  SERIAL          PRIMARY KEY,
    profile_id          BIGINT          NOT NULL,
    created_at          TIMESTAMP       DEFAULT CURRENT_TIMESTAMP,
    activation_status   VARCHAR(64)     NOT NULL
);

CREATE INDEX idx_deactivation_log_profile ON mca_deactivation_log (profile_id);
