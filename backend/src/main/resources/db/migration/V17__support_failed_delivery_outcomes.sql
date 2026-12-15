ALTER TABLE orders DROP CONSTRAINT orders_status_check,
 ADD CONSTRAINT orders_status_check CHECK (status IN ('PENDING_PAYMENT','PLACED','ACCEPTED','PREPARING','READY_FOR_PICKUP',
    'OUT_FOR_DELIVERY','DELIVERED','DELIVERY_FAILED','PAYMENT_FAILED','REJECTED','CANCELLED'));
ALTER TABLE order_status_history DROP CONSTRAINT order_status_history_new_status_check,
 ADD CONSTRAINT order_status_history_new_status_check CHECK (new_status IN ('PENDING_PAYMENT','PLACED','ACCEPTED','PREPARING','READY_FOR_PICKUP',
    'OUT_FOR_DELIVERY','DELIVERED','DELIVERY_FAILED','PAYMENT_FAILED','REJECTED','CANCELLED'));

ALTER TABLE payments DROP CONSTRAINT payments_status_check,
 ADD CONSTRAINT payments_status_check CHECK (status IN ('PENDING','AUTHORIZED','PAID','VOIDED','FAILED','REFUNDED')),
 ADD CONSTRAINT payments_voided_cash_check CHECK (status <> 'VOIDED' OR method = 'CASH');
ALTER TABLE payment_status_history DROP CONSTRAINT payment_status_history_new_status_check,
 ADD CONSTRAINT payment_status_history_new_status_check CHECK (new_status IN ('PENDING','AUTHORIZED','PAID','VOIDED','FAILED','REFUNDED'));

ALTER TABLE delivery_assignments DROP CONSTRAINT delivery_assignments_status_check,
 DROP CONSTRAINT delivery_assignments_check,
 ADD CONSTRAINT delivery_assignments_status_check CHECK (status IN ('ACTIVE','COMPLETED','FAILED')),
 ADD CONSTRAINT delivery_assignments_closed_at_check CHECK ((status = 'ACTIVE') = (completed_at IS NULL));
ALTER TABLE delivery_assignment_history DROP CONSTRAINT delivery_assignment_history_new_status_check,
 ADD CONSTRAINT delivery_assignment_history_new_status_check CHECK (new_status IN ('ACTIVE','COMPLETED','FAILED'));

CREATE OR REPLACE FUNCTION validate_order_foundation_update() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF (NEW.customer_id,NEW.restaurant_id,NEW.branch_id,NEW.currency,
     NEW.merchandise_subtotal,NEW.delivery_fee,NEW.discount_total,NEW.final_total,NEW.created_at)
    IS DISTINCT FROM
    (OLD.customer_id,OLD.restaurant_id,OLD.branch_id,OLD.currency,
     OLD.merchandise_subtotal,OLD.delivery_fee,OLD.discount_total,OLD.final_total,OLD.created_at) THEN
   RAISE EXCEPTION 'Order context and purchase totals are immutable' USING ERRCODE='23514';
 END IF;
 IF NEW.status<>OLD.status AND NOT (
   (OLD.status='PENDING_PAYMENT' AND NEW.status IN ('PLACED','PAYMENT_FAILED','CANCELLED')) OR
   (OLD.status='PLACED' AND NEW.status IN ('ACCEPTED','REJECTED','CANCELLED')) OR
   (OLD.status='ACCEPTED' AND NEW.status IN ('PREPARING','REJECTED')) OR
   (OLD.status='PREPARING' AND NEW.status='READY_FOR_PICKUP') OR
   (OLD.status='READY_FOR_PICKUP' AND NEW.status IN ('OUT_FOR_DELIVERY','DELIVERY_FAILED')) OR
   (OLD.status='OUT_FOR_DELIVERY' AND NEW.status IN ('DELIVERED','DELIVERY_FAILED'))) THEN
   RAISE EXCEPTION 'Invalid order status transition' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION validate_payment_foundation_update() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF (NEW.order_id,NEW.method,NEW.amount,NEW.currency,NEW.created_at) IS DISTINCT FROM
    (OLD.order_id,OLD.method,OLD.amount,OLD.currency,OLD.created_at) THEN
   RAISE EXCEPTION 'Payment order, method and amount are immutable' USING ERRCODE='23514';
 END IF;
 IF NEW.status<>OLD.status AND NOT (
   (OLD.method='CASH' AND OLD.status='PENDING' AND NEW.status IN ('PAID','VOIDED')) OR
   (OLD.method='CARD' AND OLD.status='PENDING' AND NEW.status IN ('AUTHORIZED','FAILED')) OR
   (OLD.method='CARD' AND OLD.status='AUTHORIZED' AND NEW.status IN ('PAID','FAILED')) OR
   (OLD.status='PAID' AND NEW.status='REFUNDED')) THEN
   RAISE EXCEPTION 'Invalid payment status transition' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION validate_delivery_assignment_update() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF (NEW.order_id,NEW.driver_id,NEW.assigned_by,NEW.assigned_at) IS DISTINCT FROM
    (OLD.order_id,OLD.driver_id,OLD.assigned_by,OLD.assigned_at) THEN
   RAISE EXCEPTION 'Delivery assignment context is immutable' USING ERRCODE='23514';
 END IF;
 IF NEW.status<>OLD.status AND NOT
    (OLD.status='ACTIVE' AND NEW.status IN ('COMPLETED','FAILED')) THEN
   RAISE EXCEPTION 'Invalid delivery assignment transition' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
