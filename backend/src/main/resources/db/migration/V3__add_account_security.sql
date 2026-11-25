ALTER TABLE registered_user
    ADD COLUMN reset_token_hash varchar(64) UNIQUE,
    ADD COLUMN reset_requested_at timestamp with time zone,
    ADD COLUMN reset_expires_at timestamp with time zone,
    ADD CONSTRAINT ck_password_reset_expiry CHECK ((reset_token_hash IS NULL) = (reset_expires_at IS NULL));

CREATE TABLE login_session (
    id uuid PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES registered_user ON DELETE CASCADE,
    expires_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL,
    CHECK (last_seen_at <= expires_at)
);
CREATE INDEX ix_login_session_owner ON login_session (user_id);
CREATE INDEX ix_login_session_expiry ON login_session (expires_at);
CREATE INDEX ix_login_session_last_seen ON login_session (last_seen_at);
