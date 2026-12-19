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
   (OLD.status='ACCEPTED' AND NEW.status IN ('PREPARING','REJECTED','CANCELLED')) OR
   (OLD.status='PREPARING' AND NEW.status IN ('READY_FOR_PICKUP','CANCELLED')) OR
   (OLD.status='READY_FOR_PICKUP' AND NEW.status IN ('OUT_FOR_DELIVERY','DELIVERY_FAILED','CANCELLED')) OR
   (OLD.status='OUT_FOR_DELIVERY' AND NEW.status IN ('DELIVERED','DELIVERY_FAILED'))) THEN
   RAISE EXCEPTION 'Invalid order status transition' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;

ALTER TABLE admin_audit_log DROP CONSTRAINT admin_audit_log_action_type_check,
 DROP CONSTRAINT admin_audit_log_target_entity_type_check,
 ADD CONSTRAINT admin_audit_log_action_target_check CHECK (
   (target_entity_type='USER' AND action_type IN ('ACCOUNT_SUSPENDED','ACCOUNT_REACTIVATED'))
   OR (target_entity_type='ORDER' AND action_type='ORDER_CANCELLED'));
CREATE UNIQUE INDEX admin_order_cancelled_once ON admin_audit_log(target_entity_id)
 WHERE target_entity_type='ORDER' AND action_type='ORDER_CANCELLED';

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check,
 ADD CONSTRAINT notifications_type_check CHECK (type IN (
   'ORDER_ACCEPTED','ORDER_REJECTED','ORDER_PREPARING','ORDER_READY_FOR_PICKUP',
   'ORDER_OUT_FOR_DELIVERY','ORDER_DELIVERED','ORDER_DELIVERY_FAILED','ORDER_CANCELLED','DELIVERY_ASSIGNED',
   'RESTAURANT_APPLICATION_APPROVED','RESTAURANT_APPLICATION_REJECTED'));

CREATE TABLE promotion_redemption_restorations (
 redemption_id UUID PRIMARY KEY REFERENCES promotion_redemptions(id),
 restored_at TIMESTAMPTZ NOT NULL
);
CREATE TRIGGER promotion_redemption_restorations_immutable
 BEFORE UPDATE OR DELETE ON promotion_redemption_restorations
 FOR EACH ROW EXECUTE FUNCTION protect_promotion_history();
