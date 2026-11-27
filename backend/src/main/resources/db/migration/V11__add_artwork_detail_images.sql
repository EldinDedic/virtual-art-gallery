ALTER TABLE imageentity
    ADD COLUMN artwork_detail_image boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_artwork_detail_image_owner
        CHECK (NOT artwork_detail_image OR (artwork_id IS NOT NULL AND newletter_id IS NULL));
