CREATE TABLE auto_transfer (
    id BIGSERIAL PRIMARY KEY,
    source_event_type TEXT NOT NULL,
    source_event_id TEXT NOT NULL,
    source_event_metadata TEXT NOT NULL,
    flow_type TEXT NOT NULL,
    transfer_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ(3) NOT NULL
);

CREATE INDEX auto_transfer_idx_payout_transfer_id ON auto_transfer (transfer_id);
