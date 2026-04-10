CREATE TABLE alipay_plus_partial_refund (
    id BIGSERIAL PRIMARY KEY,
    refund_request_id VARCHAR(255) NOT NULL,
    refund_transfer_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ(3) NOT NULL
);

CREATE UNIQUE INDEX idx_aplus_partial_refund_request_id ON alipay_plus_partial_refund(refund_request_id);
