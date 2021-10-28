CREATE TABLE IF NOT EXISTS system_option
(
    id SERIAL PRIMARY KEY,
    option_key VARCHAR(100) NOT NULL,
    value TEXT NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    created_date TIMESTAMP NOT NULL,
    active BOOLEAN NOT NULL
    );

CREATE INDEX idx_system_option_key_active on system_option (option_key, active);