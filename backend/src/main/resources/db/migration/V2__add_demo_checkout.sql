ALTER TABLE shopping_order
    ADD COLUMN checkout_request_id uuid NOT NULL,
    ADD COLUMN total_amount numeric(12, 2) NOT NULL CHECK (total_amount >= 0),
    ADD CONSTRAINT uq_order_checkout_request UNIQUE (customer_id, checkout_request_id),
    DROP CONSTRAINT shopping_order_orderstatus_check,
    ADD CONSTRAINT ck_shopping_order_status CHECK (orderstatus IN ('PE', 'PA', 'PR', 'SH', 'CM', 'CA', 'RE', 'RJ'));

ALTER TABLE orderposition
    ADD COLUMN amount numeric(12, 2) NOT NULL CHECK (amount >= 0),
    ADD COLUMN artwork_title varchar(255) NOT NULL,
    ALTER COLUMN ordertyp SET NOT NULL,
    ADD CONSTRAINT ck_orderposition_rental_dates CHECK (
        (ordertyp = 'R' AND rentstarttime IS NOT NULL AND rentendtime IS NOT NULL)
        OR (ordertyp = 'U' AND rentstarttime IS NULL AND rentendtime IS NULL)
    );
