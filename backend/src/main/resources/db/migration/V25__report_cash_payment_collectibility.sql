CREATE VIEW cash_payment_collectibility WITH (security_invoker = true) AS
SELECT p.id AS payment_id,
       p.order_id,
       o.status AS order_status,
       p.status AS payment_status,
       p.amount,
       p.currency,
       CASE WHEN p.status = 'PENDING'
                  AND o.status IN ('PLACED', 'ACCEPTED', 'PREPARING', 'READY_FOR_PICKUP', 'OUT_FOR_DELIVERY')
           THEN p.amount ELSE 0 END AS collectible_amount,
       p.status = 'PENDING' AND o.status IN ('CANCELLED', 'REJECTED') AS legacy_pending_closed_order
FROM payments p
JOIN orders o ON o.id = p.order_id
WHERE p.method = 'CASH';
