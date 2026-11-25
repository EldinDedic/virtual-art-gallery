ALTER TABLE registered_user
    ADD COLUMN privacy_notice_version varchar(20),
    ADD COLUMN privacy_acknowledged_at timestamp with time zone,
    ADD CONSTRAINT ck_registered_user_privacy_notice CHECK (
        (privacy_notice_version IS NULL) = (privacy_acknowledged_at IS NULL)
    );
