CREATE TABLE balance_deposit_withdrawal (
    id BIGSERIAL PRIMARY KEY,
    withdrawal_transaction_id BIGINT NOT NULL,
    deposit_transfer_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ(3) NOT NULL
);

CREATE INDEX balance_deposit_withdrawal_idx_withdrawal_transaction_id ON balance_deposit_withdrawal(withdrawal_transaction_id);
