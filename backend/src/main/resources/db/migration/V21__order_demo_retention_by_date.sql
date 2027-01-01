-- Die lokale Demo ruft diese Funktion regelmäßig mit p_keep = 20 auf.
-- Offene Vorgänge, ungeklärte Kautionen, aktuelle Hinweise und ungeprüfte Schäden schützen.
CREATE OR REPLACE FUNCTION prune_demo_order_history(p_keep integer)
RETURNS integer
LANGUAGE plpgsql
AS $$
DECLARE
    old_order_ids bigint[];
    removed_deposit_ids bigint[];
    removed_sale_artworks bigint[];
    removed_count integer;
BEGIN
    IF p_keep < 1 THEN
        RAISE EXCEPTION 'Aufbewahrungsanzahl muss positiv sein';
    END IF;

    -- Bei laufendem Checkout oder Übergabe im nächsten Zeitintervall erneut versuchen.
    BEGIN
        LOCK TABLE artwork, shopping_order, orderposition, rental_deposit IN EXCLUSIVE MODE NOWAIT;
    EXCEPTION WHEN lock_not_available THEN
        RETURN 0;
    END;

    SELECT ARRAY(
        SELECT old.orderid
        FROM (
            SELECT orderid, customer_id FROM shopping_order
            WHERE upper(orderstatus) IN ('CM', 'CA', 'RE', 'RJ')
            ORDER BY dateoforder DESC, orderid DESC OFFSET p_keep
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
        DELETE FROM orderposition p USING shopping_order o
        WHERE p.order_id = o.orderid AND p.order_id = ANY(old_order_ids)
        RETURNING p.rental_deposit_id, p.artwork_id, p.ordertyp, o.orderstatus
    )
    SELECT array_agg(DISTINCT rental_deposit_id) FILTER (WHERE rental_deposit_id IS NOT NULL),
           array_agg(DISTINCT artwork_id) FILTER (WHERE upper(ordertyp) = 'U' AND upper(orderstatus) = 'CM')
    INTO removed_deposit_ids, removed_sale_artworks FROM removed;

    DELETE FROM shopping_order WHERE orderid = ANY(old_order_ids);
    GET DIAGNOSTICS removed_count = ROW_COUNT;

    -- Eine entfernte alte Demo-Kaufbestellung gibt das Werk frei, sofern kein anderer Verkauf besteht.
    UPDATE artwork a SET sold = false
    WHERE a.id = ANY(removed_sale_artworks)
        AND NOT EXISTS (
            SELECT 1 FROM orderposition p JOIN shopping_order o ON o.orderid = p.order_id
            WHERE p.artwork_id = a.id AND upper(p.ordertyp) = 'U'
              AND upper(o.orderstatus) IN ('PA', 'PR', 'SH', 'CM')
        );

    -- Nur Kautionen der entfernten Positionen löschen, sofern kein Verweis mehr besteht.
    DELETE FROM rental_deposit d
    WHERE d.id = ANY(removed_deposit_ids)
      AND NOT EXISTS (SELECT 1 FROM orderposition p WHERE p.rental_deposit_id = d.id);

    RETURN removed_count;
END;
$$;
