CREATE TABLE payment_checkouts (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider VARCHAR(32) NOT NULL,
    external_subscription_id VARCHAR(120),
    external_payment_id VARCHAR(120) NOT NULL,
    billing_cycle VARCHAR(16) NOT NULL,
    payment_method VARCHAR(24) NOT NULL,
    amount_brl NUMERIC(10, 2) NOT NULL CHECK (amount_brl > 0),
    status VARCHAR(24) NOT NULL,
    checkout_url VARCHAR(500),
    pix_copy_paste VARCHAR(2000),
    pix_qr_code_base64 TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_payment_checkouts_provider_payment UNIQUE (provider, external_payment_id)
);

CREATE INDEX idx_payment_checkouts_user
    ON payment_checkouts (user_id, created_at DESC);

CREATE INDEX idx_payment_checkouts_provider_sub_created
    ON payment_checkouts (provider, external_subscription_id, created_at DESC);

CREATE TABLE payment_webhook_events (
    id BIGSERIAL PRIMARY KEY,
    provider VARCHAR(32) NOT NULL,
    external_event_id VARCHAR(120) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    external_payment_id VARCHAR(120),
    external_subscription_id VARCHAR(120),
    processing_outcome VARCHAR(64) NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_payment_webhook_provider_event UNIQUE (provider, external_event_id)
);
