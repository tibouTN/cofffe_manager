-- Step 2b-2: Single-use hashed tokens for email verification and password reset,
-- plus session_version on users so password resets immediately revoke active sessions.

ALTER TABLE users
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE auth_tokens (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_type  TEXT NOT NULL,
    token_hash  TEXT NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_auth_tokens_type CHECK (token_type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    CONSTRAINT uq_auth_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX idx_auth_tokens_user_type ON auth_tokens (user_id, token_type);
