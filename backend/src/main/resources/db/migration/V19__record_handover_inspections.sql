ALTER TABLE orderposition
    ADD COLUMN handed_over_at timestamp with time zone,
    ADD COLUMN return_condition varchar(20),
    ADD COLUMN return_notes varchar(1000),
    ADD COLUMN damage_reviewed_at timestamp with time zone,
    ADD CONSTRAINT ck_handover_not_continuation CHECK (handed_over_at IS NULL OR NOT rental_continuation),
    ADD CONSTRAINT ck_return_condition CHECK (return_condition IS NULL OR
        (ordertyp = 'R' AND pickup_reported_at IS NOT NULL AND
         return_condition IN ('NO_DAMAGE', 'MINOR_DAMAGE', 'MAJOR_DAMAGE'))),
    ADD CONSTRAINT ck_return_notes CHECK (return_notes IS NULL OR return_condition IS NOT NULL),
    ADD CONSTRAINT ck_damage_review CHECK (damage_reviewed_at IS NULL OR
        (return_condition IS NOT NULL AND return_condition IN ('MINOR_DAMAGE', 'MAJOR_DAMAGE')));
