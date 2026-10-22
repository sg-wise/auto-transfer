 CREATE TABLE fet_linkable_deposit (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL,
    deposit_step_id BIGINT NOT NULL UNIQUE,
    deposit_event_time TIMESTAMPTZ(3) NOT NULL,
    deposit_transfer_id TEXT NOT NULL,
    deposit_balance_id BIGINT NOT NULL,
    deposit_amount NUMERIC(19, 4) NOT NULL,
    deposit_currency VARCHAR(3) NOT NULL,
    conversion_id BIGINT NOT NULL,
    converted_amount NUMERIC(19, 4) NOT NULL,
    converted_currency VARCHAR(3) NOT NULL,
    withdrawal_quote_id TEXT UNIQUE,
    quote_linked_at TIMESTAMPTZ(3),
    withdrawal_transfer_id BIGINT UNIQUE,
    transfer_linked_at TIMESTAMPTZ(3),
    created_at TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX fet_linkable_deposit_unlinked_lookup_idx
    ON fet_linkable_deposit (profile_id, converted_currency, deposit_event_time DESC, converted_amount)
    WHERE withdrawal_transfer_id IS NULL;
