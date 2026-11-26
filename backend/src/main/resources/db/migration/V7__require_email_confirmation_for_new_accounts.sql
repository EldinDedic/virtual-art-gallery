ALTER TABLE registered_user
    ADD COLUMN activation_token_hash varchar(64),
    ADD COLUMN activation_expires_at timestamp with time zone,
    ADD CONSTRAINT ck_registered_user_activation_pair
        CHECK ((activation_token_hash IS NULL) = (activation_expires_at IS NULL));

CREATE UNIQUE INDEX ux_registered_user_activation_token
    ON registered_user (activation_token_hash)
    WHERE activation_token_hash IS NOT NULL;
