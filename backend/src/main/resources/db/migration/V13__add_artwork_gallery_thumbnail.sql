ALTER TABLE artwork
    ADD COLUMN gallery_thumbnail_id bigint UNIQUE REFERENCES imageentity;
