CREATE TABLE IF NOT EXISTS notification_log
(
    id                  SERIAL          PRIMARY KEY,
    user_id             BIGINT          NOT NULL,
    profile_id          BIGINT          DEFAULT NULL,
    notified_at         TIMESTAMP       DEFAULT CURRENT_TIMESTAMP,
    notification_id     VARCHAR(255)    NOT NULL
);

CREATE INDEX idx_notification_log_user ON notification_log (user_id);
