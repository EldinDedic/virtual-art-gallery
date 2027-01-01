-- Die lokale Demo ruft diese Funktion regelmäßig mit p_keep = 20 auf.
-- Offene Vorgänge, ungeklärte Kautionen, aktuelle Hinweise und ungeprüfte Schäden schützen.
CREATE FUNCTION prune_demo_order_history(p_keep integer)
RETURNS integer
LANGUAGE plpgsql
AS $$
DECLARE
    old_order_ids bigint[];
    removed_deposit_ids bigint[];
    removed_count integer;
BEGIN
    IF p_keep < 1 THEN
        RAISE EXCEPTION 'Aufbewahrungsanzahl muss positiv sein';
    END IF;

    -- Bei laufendem Checkout oder Übergabe im nächsten Zeitintervall erneut versuchen.
    BEGIN
        LOCK TABLE shopping_order, orderposition, rental_deposit IN EXCLUSIVE MODE NOWAIT;
    EXCEPTION WHEN lock_not_available THEN
        RETURN 0;
    END;

    SELECT ARRAY(
        SELECT old.orderid
        FROM (
            SELECT orderid, customer_id FROM shopping_order
            WHERE upper(orderstatus) IN ('CM', 'CA', 'RE', 'RJ')
            ORDER BY orderid DESC OFFSET p_keep
        ) old
        WHERE NOT EXISTS (
            SELECT 1
            FROM orderposition p
            LEFT JOIN rental_deposit d ON d.id = p.rental_deposit_id
            WHERE p.order_id = old.orderid
                AND (
                    (p.return_condition IN ('MINOR_DAMAGE', 'MAJOR_DAMAGE') AND p.damage_reviewed_at IS NULL)
                    OR (d.id IS NOT NULL AND d.credited_on IS NULL AND d.refund_initiated_at IS NULL)
                    OR d.refund_initiated_at > now() - interval '3 days'
                    OR (p.ordertyp = 'R' AND EXISTS (
                        SELECT 1 FROM orderposition q
                        JOIN shopping_order active ON active.orderid = q.order_id
                        WHERE upper(active.orderstatus) IN ('PE', 'PA', 'PR', 'SH')
                          AND q.ordertyp = 'R'
                          AND q.artwork_id = p.artwork_id
                          AND active.customer_id = old.customer_id
                    ))
                )
        )
    ) INTO old_order_ids;

    IF cardinality(old_order_ids) = 0 THEN
        RETURN 0;
    END IF;

    WITH removed AS (
        DELETE FROM orderposition WHERE order_id = ANY(old_order_ids)
        RETURNING rental_deposit_id
    )
    SELECT array_agg(DISTINCT rental_deposit_id) FILTER (WHERE rental_deposit_id IS NOT NULL)
    INTO removed_deposit_ids FROM removed;

    DELETE FROM shopping_order WHERE orderid = ANY(old_order_ids);
    GET DIAGNOSTICS removed_count = ROW_COUNT;

    -- Nur Kautionen der entfernten Positionen löschen, sofern kein Verweis mehr besteht.
    DELETE FROM rental_deposit d
    WHERE d.id = ANY(removed_deposit_ids)
      AND NOT EXISTS (SELECT 1 FROM orderposition p WHERE p.rental_deposit_id = d.id);

    RETURN removed_count;
END;
$$;
