ALTER TABLE artwork ADD COLUMN sold boolean NOT NULL DEFAULT false;

UPDATE artwork a
SET sold = true
WHERE EXISTS (
    SELECT 1
    FROM orderposition p
    JOIN shopping_order o ON o.orderid = p.order_id
    WHERE p.artwork_id = a.id
      AND upper(p.ordertyp) = 'U'
      AND upper(o.orderstatus) IN ('PA', 'PR', 'SH', 'CM')
);
