ALTER TABLE users ADD COLUMN email_verification_epoch bigint NOT NULL DEFAULT 0;
ALTER TABLE restaurant_memberships ADD COLUMN staff_verification_epoch bigint;

ALTER TABLE restaurant_memberships ADD CONSTRAINT membership_staff_verification_check
 CHECK (staff_verification_epoch IS NULL OR (membership_type = 'STAFF' AND staff_verification_epoch >= 0));

CREATE OR REPLACE FUNCTION update_user_security_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.email IS DISTINCT FROM OLD.email THEN
   NEW.email_verified_at := NULL;
   NEW.email_verification_epoch := OLD.email_verification_epoch + 1;
 END IF;
 IF (NEW.password_hash, NEW.status, NEW.email) IS DISTINCT FROM
    (OLD.password_hash, OLD.status, OLD.email) THEN
   NEW.auth_version := OLD.auth_version + 1;
 END IF;
 NEW.updated_at := CURRENT_TIMESTAMP;
 RETURN NEW;
END $$;

-- Only evidence recorded before the migration can preserve initial staff access.
UPDATE restaurant_memberships AS m
SET staff_verification_epoch = u.email_verification_epoch
FROM users AS u
WHERE m.user_id = u.id AND m.membership_type = 'STAFF' AND u.email_verified_at IS NOT NULL;

UPDATE users AS u
SET auth_version = u.auth_version + 1
WHERE u.email_verified_at IS NULL AND EXISTS (
 SELECT 1 FROM user_roles AS r WHERE r.user_id = u.id AND r.role_name = 'RESTAURANT_STAFF'
);

CREATE VIEW verified_restaurant_staff AS
SELECT m.restaurant_id,m.user_id
FROM restaurant_memberships AS m
JOIN users AS u ON u.id = m.user_id
WHERE m.membership_type = 'STAFF' AND u.status = 'ACTIVE' AND u.email_verified_at IS NOT NULL
 AND m.staff_verification_epoch = u.email_verification_epoch;

CREATE TABLE staff_invitations (
 id uuid PRIMARY KEY,
 restaurant_id uuid NOT NULL REFERENCES restaurants(id),
 email varchar(254) NOT NULL CHECK (email = lower(btrim(email)) AND length(email) > 0),
 invited_by uuid NOT NULL REFERENCES users(id),
 role varchar(16) NOT NULL CHECK (role = 'STAFF'),
 branch_ids uuid[] NOT NULL CHECK (cardinality(branch_ids) <= 20 AND array_position(branch_ids, NULL) IS NULL),
 token_hash char(64) NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
 state varchar(16) NOT NULL CHECK (state IN ('PENDING','ACCEPTED','REVOKED','EXPIRED')),
 delivery_state varchar(16) NOT NULL CHECK (delivery_state IN ('PENDING','SENT','FAILED','SIMULATED')),
 delivery_id uuid NOT NULL,
 generation bigint NOT NULL CHECK (generation > 0),
 created_at timestamptz NOT NULL,
 expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
 required_membership_user uuid REFERENCES users(id),
 accepted_by uuid REFERENCES users(id),
 accepted_at timestamptz,
 CHECK ((accepted_by IS NOT NULL) = (state = 'ACCEPTED')),
 CHECK ((accepted_at IS NOT NULL) = (state = 'ACCEPTED'))
);

CREATE UNIQUE INDEX staff_invitations_pending_uq ON staff_invitations(restaurant_id,email)
 WHERE state = 'PENDING';
CREATE INDEX staff_invitations_restaurant_idx ON staff_invitations(restaurant_id,created_at DESC,id DESC);
CREATE INDEX staff_invitations_expiration_idx ON staff_invitations(expires_at,id) WHERE state = 'PENDING';

CREATE TABLE staff_invitation_audit (
 id uuid PRIMARY KEY,
 restaurant_id uuid NOT NULL REFERENCES restaurants(id),
 invitation_id uuid REFERENCES staff_invitations(id),
 generation bigint CHECK (generation > 0),
 actor_id uuid REFERENCES users(id),
 affected_user_id uuid REFERENCES users(id),
 event varchar(32) NOT NULL CHECK (event IN ('CREATED','RESENT','DELIVERY_ATTEMPT','DELIVERY_SENT',
  'DELIVERY_FAILED','DELIVERY_SIMULATED','ACCEPTED','PERMISSION_ACTIVATED','PERMISSION_RESTRICTED',
  'PERMISSION_REMOVED','EXPIRED','REVOKED')),
 occurred_at timestamptz NOT NULL,
 CHECK (invitation_id IS NOT NULL OR affected_user_id IS NOT NULL)
);

CREATE INDEX staff_invitation_audit_restaurant_idx ON staff_invitation_audit(restaurant_id,occurred_at DESC,id DESC);

CREATE FUNCTION protect_staff_invitation_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 RAISE EXCEPTION 'Staff invitation audit records are immutable' USING ERRCODE='23514';
END $$;

CREATE TRIGGER staff_invitation_audit_immutable BEFORE UPDATE OR DELETE ON staff_invitation_audit
 FOR EACH ROW EXECUTE FUNCTION protect_staff_invitation_audit();

INSERT INTO staff_invitation_audit(id,restaurant_id,affected_user_id,event,occurred_at)
SELECT gen_random_uuid(),m.restaurant_id,m.user_id,'PERMISSION_RESTRICTED',CURRENT_TIMESTAMP
FROM restaurant_memberships m JOIN users u ON u.id=m.user_id
WHERE m.membership_type='STAFF' AND u.email_verified_at IS NULL;
