CREATE TABLE IF NOT EXISTS profile_receive_only_account(
    id BIGSERIAL PRIMARY KEY,
    ccy VARCHAR(3) NOT NULL,
    profile_id BIGINT NOT NULL,
    recipient_id BIGINT NOT NULL,
    active BOOLEAN DEFAULT false,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS profile_receive_only_account_idx_profileId_recipientId_ccy on profile_receive_only_account (profile_id, recipient_id, ccy);
CREATE INDEX IF NOT EXISTS profile_receive_only_account_idx_profileId_recipientId on profile_receive_only_account (profile_id, recipient_id);
