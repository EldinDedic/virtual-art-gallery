-- Nur in einer isolierten PostgreSQL-Testinstanz ausführen.
BEGIN;
CREATE TEMP TABLE artwork (id bigint PRIMARY KEY, sold boolean NOT NULL);
CREATE TEMP TABLE shopping_order (orderid bigint PRIMARY KEY, customer_id bigint, orderstatus varchar(2), dateoforder date);
CREATE TEMP TABLE rental_deposit (id bigint PRIMARY KEY, credited_on date, refund_initiated_at timestamptz);
CREATE TEMP TABLE orderposition (
    order_id bigint REFERENCES shopping_order(orderid),
    artwork_id bigint REFERENCES artwork(id),
    ordertyp varchar(1),
    rental_deposit_id bigint REFERENCES rental_deposit(id),
    return_condition varchar(20),
    damage_reviewed_at timestamptz
);

INSERT INTO shopping_order SELECT i, 1, 'CM', current_date FROM generate_series(1, 25) i;
UPDATE shopping_order SET dateoforder = current_date - 1 WHERE orderid = 25;
INSERT INTO shopping_order VALUES (30, 1, 'PA', current_date + 1);
INSERT INTO artwork VALUES (101,false),(102,false),(103,false),(104,false),(200,true),(201,true),(202,true);
INSERT INTO rental_deposit VALUES
    (10, NULL, NULL),
    (11, current_date, NULL),
    (12, NULL, now());
INSERT INTO orderposition VALUES
    (1, 101, 'R', 10, 'NO_DAMAGE', NULL),
    (2, 102, 'R', 12, 'MAJOR_DAMAGE', NULL),
    (3, 103, 'R', 11, 'NO_DAMAGE', NULL),
    (4, 104, 'R', NULL, NULL, NULL),
    (30, 104, 'R', NULL, NULL, NULL),
    (25, 200, 'U', NULL, NULL, NULL),
    (3, 201, 'U', NULL, NULL, NULL),
    (6, 201, 'U', NULL, NULL, NULL),
    (5, 202, 'U', NULL, NULL, NULL);

DO $$
BEGIN
    IF prune_demo_order_history(20) <> 2 THEN
        RAISE EXCEPTION 'FIFO muss zwei alte zulässige Bestellungen löschen';
    END IF;
    IF EXISTS (SELECT 1 FROM shopping_order WHERE orderid IN (3, 25))
        OR (SELECT count(*) FROM shopping_order WHERE orderid IN (1, 2, 4, 30)) <> 4
        OR (SELECT count(*) FROM shopping_order WHERE orderid BETWEEN 5 AND 24) <> 20
        OR EXISTS (SELECT 1 FROM rental_deposit WHERE id = 11)
        OR (SELECT sold FROM artwork WHERE id = 200)
        OR NOT (SELECT sold FROM artwork WHERE id = 201) THEN
        RAISE EXCEPTION 'Schutz, FIFO oder Löschung der verwaisten Kaution fehlgeschlagen';
    END IF;
END;
$$;

UPDATE rental_deposit SET credited_on = current_date WHERE id = 10;
UPDATE rental_deposit SET refund_initiated_at = now() - interval '4 days' WHERE id = 12;
UPDATE orderposition SET damage_reviewed_at = now() WHERE order_id = 2;
UPDATE shopping_order SET orderstatus = 'CM' WHERE orderid = 30;

DO $$
BEGIN
    IF prune_demo_order_history(20) <> 4 THEN
        RAISE EXCEPTION 'Nach Auflösung der Schutzfälle müssen vier weitere Bestellungen gelöscht werden';
    END IF;
    IF (SELECT count(*) FROM shopping_order) <> 20
        OR EXISTS (SELECT 1 FROM shopping_order WHERE orderid < 6)
        OR NOT EXISTS (SELECT 1 FROM shopping_order WHERE orderid = 30)
        OR EXISTS (SELECT 1 FROM rental_deposit)
        OR (SELECT sold FROM artwork WHERE id = 202)
        OR NOT (SELECT sold FROM artwork WHERE id = 201) THEN
        RAISE EXCEPTION 'Auflösung der Schutzfälle oder FIFO fehlgeschlagen';
    END IF;
END;
$$;
ROLLBACK;
