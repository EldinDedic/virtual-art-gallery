ALTER TABLE orderposition
    ADD COLUMN pickup_reported_at timestamp with time zone,
    ADD CONSTRAINT ck_pickup_reported_for_rental CHECK (pickup_reported_at IS NULL OR ordertyp = 'R');

ALTER TABLE rental_deposit
    ADD COLUMN refund_initiated_at timestamp with time zone,
    ADD CONSTRAINT ck_rental_deposit_single_refund CHECK (credited_on IS NULL OR refund_initiated_at IS NULL);
