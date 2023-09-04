ALTER TABLE IF EXISTS auto_transfer ADD profile_id BIGINT;

CREATE INDEX auto_transfer_idx_profile_id ON auto_transfer (profile_id);
