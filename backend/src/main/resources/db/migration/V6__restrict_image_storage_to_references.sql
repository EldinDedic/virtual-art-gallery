-- Preserve the legacy column for existing backups and reject binary payloads.
ALTER TABLE imageentity
    ADD CONSTRAINT ck_imageentity_no_binary_payload CHECK (imagedata IS NULL);
