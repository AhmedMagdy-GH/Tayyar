# Administrator passkeys, enrollment, and recovery

Platform administrator access under the production profile requires the account
password followed by a WebAuthn assertion with user verification. The password
session retains the account's ordinary roles. Administrative authority appears
only after the passkey succeeds. Enrollment requires a short-lived operator
authorization, verification of the current mailbox, and two distinct credential
public keys. Sign-in and security changes rotate the session where appropriate.
WebAuthn assertions validate against the configured origin and relying party.
Challenges expire after three minutes and are consumed once by the original
account and session.

## Configure and bootstrap

1. Configure `ADMIN_MFA_ORIGIN` as the exact HTTPS application origin, with no
   path or trailing slash. The relying party ID is its hostname. Set
   `ADMIN_MFA_PLATFORM_OWNER` to the designated platform-owner account UUID and
   `ADMIN_MFA_SECURITY_APPROVERS` to a comma-separated set of distinct security
   approver account UUIDs. Use separately approved identities in each environment.
2. Verify working staff and administrator email delivery through the environment's
   verified Resend domain. Prepare an existing verified identity for the first
   administrator and authorize its `ADMIN` role through the operator-managed
   database process. Confirm that the person controls the current mailbox.
3. Drain prior application versions before V24. V24 invalidates existing
   administrator sessions. Keep an operator available to issue enrollment
   authorization for existing administrators. Stage and verify the bootstrap
   with two suitable authenticators before allowing production traffic.
4. Generate 32 random bytes with an approved operating-system CSPRNG. Encode
   them as unpadded base64url, and calculate the SHA-256 digest of that encoded
   value. Through the migration-owner connection, use bound parameters to
   insert one row into `administrator_mfa_grants` with a new UUID, the approved
   `account_id`, purpose `BOOTSTRAP`, the hex `token_hash`, and an expiration no
   more than 30 minutes away. Send the authorization to the intended administrator
   through a separately protected operator channel. Keep only its hash in the
   database. Revoke older unfinished authorizations for that account.
5. The administrator signs in with their password, enters the authorization,
   and confirms the mailbox code. The mailbox proof authorizes enrollment.
   Two WebAuthn credentials and a valid assertion are required before Admin
   becomes available. Store the displayed recovery codes securely. They are
   released once after completed enrollment or assisted recovery.
   Verify during enrollment that the administrator can use each authenticator
   independently. The application counts distinct credential public keys.
   Device independence is an operator check with standard WebAuthn attestation.

Use the `admin-mfa` profile to exercise the same authorization rules with a
localhost origin and simulated email. The AWS staging service uses the
production profile. Smoke tests must use real staging WebAuthn verification
before issuing privileged-identity evidence.

## Manage authenticators

Open **Passkeys** from Admin. Fresh password and passkey verification are required
for authenticator management and sensitive privileges. For a replacement,
verify with another registered authenticator, register a replacement, and then
revoke the lost key. At least two distinct active credentials must remain. The
authenticator that verified the management session cannot be revoked from that
session. Revocation invalidates other affected sessions and sends a security notice.

## Assisted recovery

1. The affected administrator signs in with their password and starts a restricted
   request. Present an unused recovery code if available. The code records recovery
   evidence and never supplies Admin authority.
2. The designated platform owner and a separate security approver independently
   verify the individual's identity using the organization's approved process.
   Each signs in with fresh password and passkey proof and records a reason.
   An administrator cannot approve recovery of their own account.
3. After both approvals, the backend issues a short-lived recovery authorization
   to the affected mailbox. The administrator proves mailbox ownership and
   enrolls two replacement credentials. The old keys and recovery codes are
   revoked, affected sessions are invalidated, and successful MFA restores Admin.
4. Review `administrator_mfa_audit` and delivery results. If authorization cannot
   be delivered or expires, start a new approval request after identity verification.

## Offline emergency procedure for the sole administrator

Prepare this procedure during staging with the operator and a separate offline
material custodian. Generate high-entropy single-use material. Store its SHA-256
hash in `administrator_mfa_offline_material` for the sole active administrator.
Keep the original in an independently protected offline vault. An operator needs
both an approved migration-owner database connection and access to that material.

After verifying the affected administrator's identity, generate and record a new
short-lived authorization exactly as described for bootstrap. As the database
operator, call `issue_offline_administrator_recovery(account_id, offline_material,
authorization_hash)` using bound parameters over a protected connection. Avoid
logging the material. The function checks the active administrator count and
consumes the offline material in the same transaction that issues the recovery
grant. The migration owner controls the offline material table and the recovery
function. Complete the same
mailbox and two-authenticator recovery step, then issue new offline material
after verifying the restored account.

## Verification and deployment records

Verify password-only denial on direct Admin routes, challenge replay and expiry,
a wrong origin, denied self-approval, both recovery approvals, replacement, and
session invalidation. Confirm the published login uses the approved relying party
origin for that environment. Record the approver identities, the protected
offline material custody procedure, and the staging bootstrap and recovery
evidence before approving production. [Spring Security passkeys](https://docs.spring.io/spring-security/reference/7.1/servlet/authentication/passkeys.html) · [OWASP MFA guidance](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html) · [WebAuthn attestation formats](https://www.w3.org/TR/webauthn-3/#sctn-attestation-types)
