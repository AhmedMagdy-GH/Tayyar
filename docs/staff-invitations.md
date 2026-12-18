# Staff email verification and onboarding

Restaurant owners can invite staff within their own restaurant. Platform
administrators can invite staff within their existing administrative scope. The
supported invitation role is `STAFF`. A new membership may include up to 20 branches
from the same restaurant. A pending invitation has no effect on permissions.

A recipient signs in or registers with the invited email, then submits the invitation
explicitly. The link is valid for 24 hours. The token stays in the URL fragment until
the acceptance POST. The database stores its hash. Automated visits and ordinary GET
requests leave the invitation unchanged. A confirmed acceptance activates exactly the
permitted scope and records the result in the same PostgreSQL transaction.

## API

| Method and path under `/api/v1` | Contract |
| --- | --- |
| GET `/restaurants/{restaurantId}/staff/invitations` | Authorized tenant invitation page using `page` and `size` |
| POST `/restaurants/{restaurantId}/staff/invitations` | `{email,role:"STAFF",branchIds:[]}` returns 202 and the invitation status |
| POST `/restaurants/{restaurantId}/staff/invitations/{id}/resend` | Issues a fresh token for a pending or expired invitation and returns 202 |
| POST `/restaurants/{restaurantId}/staff/invitations/{id}/revoke` | Closes a pending invitation |
| POST `/staff-invitations/acceptance` | `{token}` requires a matching authenticated account and CSRF. Success returns `{restaurantId}`. |

The previous staff enrollment POST still accepts `{email}`. It now returns 202 with
an invitation receipt and uses an empty initial branch scope. Clients must wait for
acceptance before listing or assigning the member. The staff list includes
`accessVerified` so operators can see restricted memberships.

Missing, invalid, expired, revoked and foreign-account acceptance attempts get the
same unavailable response. An authorized invite can be issued before registration.
Delivery errors leave the invitation pending. Resending rotates the token and adds
a separate delivery attempt. Application logs do not include the token or Resend's
response body. The staff invitation audit records issuance, attempts, provider
submission, failures, expiration, revocation, acceptance and permission changes.

## Rollout

1. Confirm the sending domain in Resend and disable link tracking on the transactional
   sending domain. Provide a sending-only Resend key in `RESEND_API_KEY`, a verified
   address in `STAFF_EMAIL_FROM`, and the public HTTPS origin in `STAFF_EMAIL_ORIGIN`.
   In AWS, give only the backend task the dedicated Secrets Manager entry for Resend.
2. Drain application versions that can still grant staff by email before running V23.
   Verify an active owner or administrator can issue invitations for every affected
   restaurant. Keep an authorized operator available throughout the restricted rollout.
3. V23 preserves user accounts, membership rows and branch assignments. Memberships
   linked to an already-verified address retain their recorded verification. Staff
   without verification lose staff authority and may still sign in as customers.
   Pre-migration sessions for affected staff require fresh sign-in after the security
   version changes. Each organization can issue its own re-verification invitation.
4. Test the first rollout group in staging with synthetic recipients and restricted
   branch assignments. Confirm a GET leaves the invite pending, a matching sign-in
   can accept it, and an unrelated account or branch receives a safe denial. Review
   the invitation audit and confirm delivery through the verified domain before
   inviting other groups.
5. For a lost or expired invitation, confirm the existing membership and reissue it
   from an authorized owner or administrator. If the account address changed, use
   the verified account recovery workflow or re-verify through its current matching
   address. Escalate lost mailbox access to the platform operator. Preserve records
   and wait for successful mailbox verification before restoring the membership.

A change to the account email clears its verification and advances the verification
epoch. Previously verified tenant grants remain in history and require re-verification.
An invitation tied to an existing membership cannot recreate it after removal.

Local delivery is simulated. Integration tests use a fake provider to capture synthetic
links. Production starts only with a configured provider and HTTPS link origin.
A provider submission receipt reports that Resend accepted the request. Check the
provider's delivery evidence before treating it as received. [Resend send endpoint](https://resend.com/docs/api-reference/emails/send-email)
