-- Database-backed authentication tables: users (with BCrypt password_hash) and password_reset_tokens,
-- plus user_id foreign keys linking existing customers and support_agents to users.

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_users_role
    CHECK (role IN ('CUSTOMER', 'READER', 'AGENT', 'ADMIN'))
);

CREATE TABLE password_reset_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_password_reset_user
    FOREIGN KEY (user_id)
    REFERENCES users(id)
    ON DELETE CASCADE
);

CREATE INDEX idx_password_reset_tokens_user_id
    ON password_reset_tokens(user_id);

ALTER TABLE customers
    ADD COLUMN user_id UUID,
    ADD CONSTRAINT uk_customers_user_id UNIQUE (user_id),
    ADD CONSTRAINT fk_customers_user FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE support_agents
    ADD COLUMN user_id UUID,
    ADD CONSTRAINT uk_support_agents_user_id UNIQUE (user_id),
    ADD CONSTRAINT fk_support_agents_user FOREIGN KEY (user_id) REFERENCES users(id);
