-- Storage contract used by the Spring Security WebAuthn JDBC repositories.
CREATE TABLE user_entities (
 id varchar(128) PRIMARY KEY,
 name varchar(36) NOT NULL UNIQUE,
 display_name varchar(120) NOT NULL
);

CREATE TABLE user_credentials (
 credential_id varchar(2048) PRIMARY KEY,
 user_entity_user_id varchar(128) NOT NULL REFERENCES user_entities(id),
 public_key bytea NOT NULL UNIQUE,
 signature_count bigint NOT NULL CHECK (signature_count >= 0),
 uv_initialized boolean NOT NULL,
 backup_eligible boolean NOT NULL,
 authenticator_transports varchar(128) NOT NULL,
 public_key_credential_type varchar(40) NOT NULL,
 backup_state boolean NOT NULL,
 attestation_object bytea NOT NULL,
 attestation_client_data_json bytea,
 created timestamptz NOT NULL,
 last_used timestamptz NOT NULL,
 label varchar(80) NOT NULL
);
CREATE INDEX admin_credentials_entity_idx ON user_credentials(user_entity_user_id);

CREATE TABLE administrator_mfa_challenges (
 id uuid PRIMARY KEY,
 user_id uuid NOT NULL REFERENCES users(id),
 auth_version bigint NOT NULL,
 session_hash char(64) NOT NULL,
 purpose varchar(16) NOT NULL CHECK (purpose IN ('REGISTER','SIGN_IN','FRESH','RECOVER')),
 options text NOT NULL CHECK (length(options) <= 32000),
 expires_at timestamptz NOT NULL
);
CREATE INDEX administrator_challenges_expires_idx ON administrator_mfa_challenges(expires_at);

CREATE TABLE administrator_mfa_audit (
 id uuid PRIMARY KEY,
 account_id uuid NOT NULL REFERENCES users(id),
 actor_id uuid REFERENCES users(id),
 event varchar(48) NOT NULL,
 operator_identity text,
 occurred_at timestamptz NOT NULL
);
CREATE INDEX administrator_mfa_audit_idx ON administrator_mfa_audit(account_id,occurred_at DESC,id DESC);

CREATE FUNCTION protect_administrator_mfa_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 RAISE EXCEPTION 'Administrator MFA audit records are immutable' USING ERRCODE='23514';
END $$;

CREATE TRIGGER administrator_mfa_audit_immutable
 BEFORE UPDATE OR DELETE ON administrator_mfa_audit
 FOR EACH ROW EXECUTE FUNCTION protect_administrator_mfa_audit();

CREATE TABLE administrator_mfa_accounts (
 account_id uuid PRIMARY KEY REFERENCES users(id),
 enabled_at timestamptz NOT NULL
);

CREATE TABLE administrator_mfa_grants (
 id uuid PRIMARY KEY,
 account_id uuid NOT NULL REFERENCES users(id),
 purpose varchar(16) NOT NULL CHECK (purpose IN ('BOOTSTRAP','RECOVERY')),
 token_hash char(64) NOT NULL UNIQUE,
 expires_at timestamptz NOT NULL,
 bound_session_hash char(64),
 email varchar(254),
 email_code_hash char(64),
 email_code_expires_at timestamptz,
 email_verified_at timestamptz,
 completed_at timestamptz,
 revoked_at timestamptz
);
CREATE TABLE administrator_mfa_enrollment_keys (
 grant_id uuid NOT NULL REFERENCES administrator_mfa_grants(id),
 credential_id varchar(2048) NOT NULL,
 PRIMARY KEY (grant_id,credential_id)
);

CREATE INDEX administrator_mfa_grants_account_idx ON administrator_mfa_grants(account_id,expires_at DESC);

CREATE TABLE administrator_mfa_recovery_codes (
 account_id uuid NOT NULL REFERENCES users(id),
 code_hash char(64) NOT NULL UNIQUE,
 created_at timestamptz NOT NULL,
 used_at timestamptz,
 PRIMARY KEY (account_id,code_hash)
);

CREATE TABLE administrator_mfa_recoveries (
 id uuid PRIMARY KEY,
 account_id uuid NOT NULL REFERENCES users(id),
 recovery_code_presented boolean NOT NULL,
 created_at timestamptz NOT NULL,
 expires_at timestamptz NOT NULL,
 issued_at timestamptz
);
CREATE INDEX administrator_mfa_recoveries_account_idx ON administrator_mfa_recoveries(account_id,expires_at DESC);

CREATE TABLE administrator_mfa_recovery_approvals (
 recovery_id uuid NOT NULL REFERENCES administrator_mfa_recoveries(id),
 actor_id uuid NOT NULL REFERENCES users(id),
 responsibility varchar(16) NOT NULL CHECK (responsibility IN ('OWNER','SECURITY')),
 reason varchar(1000) NOT NULL CHECK (length(btrim(reason)) > 0),
 approved_at timestamptz NOT NULL,
 PRIMARY KEY (recovery_id,responsibility),
 UNIQUE (recovery_id,actor_id)
);

-- Password-only administrator sessions from the preceding release must authenticate again.
UPDATE users AS u
SET auth_version = u.auth_version + 1
WHERE EXISTS (SELECT 1 FROM user_roles AS r WHERE r.user_id=u.id AND r.role_name='ADMIN');

CREATE TABLE administrator_mfa_offline_material (
 account_id uuid PRIMARY KEY REFERENCES users(id),
 material_hash char(64) NOT NULL UNIQUE,
 issued_at timestamptz NOT NULL,
 consumed_at timestamptz
);

CREATE FUNCTION issue_offline_administrator_recovery(target uuid, offline_material text, authorization_hash char(64))
RETURNS uuid LANGUAGE plpgsql SECURITY INVOKER SET search_path = pg_catalog, public AS $$
DECLARE
 grant_id uuid := gen_random_uuid();
BEGIN
 IF (SELECT count(*) FROM public.users u JOIN public.user_roles r ON r.user_id=u.id
      WHERE u.status='ACTIVE' AND r.role_name='ADMIN') <> 1
    OR NOT EXISTS (SELECT 1 FROM public.users u JOIN public.user_roles r ON r.user_id=u.id
                   WHERE u.id=target AND u.status='ACTIVE' AND r.role_name='ADMIN') THEN
   RAISE EXCEPTION 'Offline procedure is available to the sole active administrator';
 END IF;

 UPDATE public.administrator_mfa_offline_material
 SET consumed_at=CURRENT_TIMESTAMP
 WHERE account_id=target AND consumed_at IS NULL
   AND material_hash=encode(sha256(convert_to(offline_material,'UTF8')),'hex');
 IF NOT FOUND THEN
   RAISE EXCEPTION 'Offline recovery authorization rejected';
 END IF;

 UPDATE public.administrator_mfa_grants SET revoked_at=CURRENT_TIMESTAMP
 WHERE account_id=target AND completed_at IS NULL AND revoked_at IS NULL;

 INSERT INTO public.administrator_mfa_grants(id,account_id,purpose,token_hash,expires_at)
 VALUES (grant_id,target,'RECOVERY',authorization_hash,CURRENT_TIMESTAMP + interval '30 minutes');

 INSERT INTO public.administrator_mfa_audit(id,account_id,event,operator_identity,occurred_at)
 VALUES (gen_random_uuid(),target,'OFFLINE_RECOVERY_AUTHORIZED',current_user,CURRENT_TIMESTAMP);
 RETURN grant_id;
END $$;

REVOKE EXECUTE ON FUNCTION issue_offline_administrator_recovery(uuid,text,char) FROM PUBLIC;
