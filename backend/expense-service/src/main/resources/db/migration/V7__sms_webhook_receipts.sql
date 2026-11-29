CREATE TABLE sms_webhook_receipts (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    transaction_id BIGINT REFERENCES transactions(id),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_sms_webhook_user_key UNIQUE (user_id, idempotency_key)
);

CREATE INDEX idx_sms_webhook_receipts_transaction_id
    ON sms_webhook_receipts(transaction_id);
