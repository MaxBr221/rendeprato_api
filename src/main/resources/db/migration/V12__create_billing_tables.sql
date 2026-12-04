CREATE TABLE user_subscriptions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    tier VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    current_period_start TIMESTAMP WITH TIME ZONE,
    current_period_end TIMESTAMP WITH TIME ZONE,
    grace_period_ends_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE billing_monthly_usages (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    year_month VARCHAR(7) NOT NULL,
    recipes_generated INTEGER NOT NULL DEFAULT 0 CHECK (recipes_generated >= 0),
    flyer_extractions INTEGER NOT NULL DEFAULT 0 CHECK (flyer_extractions >= 0),
    plans_saved INTEGER NOT NULL DEFAULT 0 CHECK (plans_saved >= 0),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_billing_usage_user_month UNIQUE (user_id, year_month)
);
