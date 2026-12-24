# Security assessment

Revision 691c39985d4a8aad597256092204764ac794e04a. This review used source, the packaged backend dependency inventory, the frontend lockfile, applicable OWASP ASVS 5.0 and API Security Top 10 controls, and read-only catalog evidence from the isolated PostgreSQL instance. No production endpoints or customer records were used. Advisory presence and architecture evidence establish release risks. They do not establish that an advisory is reachable under a given deployment mode. [OWASP ASVS](https://asvs.owasp.org/) · [OWASP API Security Top 10](https://api-security.owasp.org/editions/2023/en/0x11-t10/)

## Findings

### SEC-01 — Published advisories match packaged backend and locked frontend dependencies

**P1 · High confidence for version matches · Reachability varies · Full stack and CI**

- **Evidence and root cause.** The read-only OSV inventory mapped 97 packaged Maven components by SHA-256 against the local Maven cache. Three coordinates returned 11 advisory IDs. They were Tomcat Embed Core 11.0.24 with four, Jackson Core 3.1.5 with two, and Jackson Databind 3.1.5 with five. One embedded Spring Boot tools JAR lacked a standalone cache match. npm audit returned 18 package-level entries, three critical, six high and nine moderate. The count includes development and propagated transitive entries. Vite, Vitest, React Router and Zod are present. This SPA uses declarative BrowserRouter, so router advisories limited to other router modes need separate applicability checks. Spring MVC deserializes requests using the packaged Jackson libraries, so those runtime matches require first-pass review. CI runs build and test gates without an advisory or image gate. [Backend POM](../../backend/pom.xml#L5-L10) · [Packaged runtime evidence](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/backend-runtime-osv.json) · [Frontend npm evidence](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/frontend-npm-audit.json) · [Frontend manifest](../../frontend/package.json#L12-L32) · [BrowserRouter](../../frontend/src/main.tsx#L5-L22) · [CI](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.github/workflows/ci.yml#L19-L52) · [Representative Jackson advisory](https://github.com/advisories/GHSA-7hhh-6rmp-j9qf) · [Zod advisory](https://github.com/advisories/GHSA-mrhx-c7xc-m3w5)
- **Impact.** Release artifacts contain versions affected by public advisories. Development-server and test-tool advisories also matter for CI and developer workstations. The scan excludes container operating-system packages and Maven build and test dependencies.
- **Solution and complexity.** Medium. Update through the Spring Boot dependency line or a tested compatible override. Upgrade the frontend lockfile. Record affected modes and any time-limited accepted risk. Add advisory, SBOM and image checks to CI.
- **Required verification.** Rescan the production JAR, frontend lockfile and deployed images. Run normal API validation, route transitions, authentication, build, and dependency integrity tests after upgrades.

### SEC-02 — Staff grants trust an address whose ownership has not been established

**P1 · High confidence in grant behavior · Source-verified trust gap · Identity and restaurant staff**

- **Evidence and root cause.** Registration creates an active customer account using the submitted normalized address. Restaurant staff enrollment resolves that address to an account and checks status before creating membership and granting the staff role. The lookup returns only ID and status, so verified email or explicit acceptance by an independently established identity is not enforced there. [Registration](../../backend/src/main/java/com/tayyar/auth/RegistrationService.java#L32-L52) · [User verification state](../../backend/src/main/java/com/tayyar/user/User.java#L26-L34) · [Staff grant](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffService.java#L42-L62) · [Recipient lookup](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffStore.java#L29-L41)
- **Impact.** An owner recruiting by email can grant tenant privileges to an account that has not demonstrated control of that mailbox. This can expose branch order operations after a branch assignment. Active account and tenant-scope checks do not establish mailbox ownership.
- **Solution and complexity.** High. Require verified recipients or a signed, expiring, one-use invitation bound to the verified account and tenant. Separate pending invitations from active membership. Plan handling for current unverified staff and audit grant acceptance.
- **Required regression tests.** Unverified recipients cannot acquire active staff access through normal enrollment. Test invitation expiry, reuse rejection, acceptance by the intended verified account, membership revocation and existing tenant checks.

### SEC-03 — Platform administration uses single-factor password sign-in

**P1 · High confidence in repository behavior · Production control gap · Identity and platform administration**

- **Evidence and root cause.** The authentication manager resolves a user, checks a password and account status, and issues the session principal and role authorities. The same session can reach global ADMIN routes, with no MFA or step-up in the examined login and authorization paths. [Authentication manager](../../backend/src/main/java/com/tayyar/auth/IdentityAuthenticationManager.java#L28-L46) · [Session creation](../../backend/src/main/java/com/tayyar/auth/AuthController.java#L48-L60) · [Admin role gates](../../backend/src/main/java/com/tayyar/auth/IdentitySecurityConfiguration.java#L145-L155)
- **Impact.** A single compromised administrator credential can exercise platform-wide status, dispatch and support operations. The final identity provider or compensating production controls could not be verified.
- **Solution and complexity.** High. Enforce MFA with an approved identity provider or an application-managed factor and recovery policy. Require step-up for materially privileged commands and audit associated events.
- **Required regression tests.** Password-only sessions cannot access privileged actions after enforcement. Test factor completion, fallback and recovery, revoked sessions, and customer authentication separately.

### SEC-04 — Reverse-proxy clients can share authentication throttles

**P1 · High confidence in address keying · Deployment-dependent availability risk · Auth and edge**

- **Evidence and root cause.** CSRF, login and registration use the servlet remote address as part of the limiter identity. Forwarded headers are disabled. In a deployment where the app only sees one proxy peer address, that makes callers on that peer share a quota. Local loopback tests did not measure this topology, which the deployment guide leaves open. [Throttle entry points](../../backend/src/main/java/com/tayyar/auth/AuthController.java#L30-L60) · [Forwarding configuration](../../backend/src/main/resources/application-production.properties#L1-L7) · [Deployment contract](../docker-deployment-readiness.md#L152-L157)
- **Impact.** Normal aggregate traffic could prevent other users from acquiring CSRF tokens, signing in, or registering until the next window. This is a release risk if the selected edge topology aggregates remote addresses.
- **Solution and complexity.** Medium. Define a trusted ingress boundary, normalize an edge-verified client identity, preserve account and device-independent budgets, and keep direct backend access restricted. Document NAT behavior and monitor throttling by endpoint.
- **Required regression tests.** In a staging-like proxy setup, verify per-client isolation, shared-IP handling, bounded requests and trusted header handling.

### SEC-05 — Runtime database permissions include migration history writes

**P2 · High confidence · Verified catalog evidence · PostgreSQL bootstrap**

- **Evidence and root cause.** Default table DML grants apply to migration-owner tables created after initialization, including Flyway history. The isolated runtime grant inspection showed history UPDATE permission while schema CREATE was false. No history rows were changed during this audit. The normal integration test loads a separate V1000 test-resource migration that revokes these grants. That fixture hides the production-bootstrap mismatch tracked in QA-04. Previous audit evidence identifies the same deployment grant. [Bootstrap grants](../../docker/postgres/init/10-create-local-roles-and-database.sh#L38-L48) · [Earlier grant evidence](../final-system-audit.md#L59-L69) · [Current verification](verification.md)
- **Impact.** The application role has unnecessary write authority over release metadata. Runtime and migrator role separation is therefore incomplete for metadata integrity.
- **Solution and complexity.** Medium. Revoke history writes for new and existing databases. Validate and document the application grants against an explicit least-privilege matrix.
- **Required regression tests.** Run fresh and upgrade migrations and assert through the privilege catalog that runtime cannot INSERT, UPDATE, or DELETE Flyway history. Verify business and session writes retain required privileges.

## Defensive control coverage

| Control family | Source evidence and limit |
| --- | --- |
| Authentication, sessions and CSRF | BCrypt cost 12, a dummy hash on missing-account login, session rotation, JDBC-backed state, HttpOnly cookies, Secure production profile and a CSRF header flow. Browser login worked on the explicit HTTP-local profile. Identity recovery and production factor lifecycle were unverified. [Security configuration](../../backend/src/main/java/com/tayyar/auth/IdentitySecurityConfiguration.java#L38-L88) · [Base cookie configuration](../../backend/src/main/resources/application.properties#L23-L32) · [Browser client](../../frontend/src/api/client.ts#L25-L67) |
| Authorization and tenant boundaries | Route role checks coexist with service and resource-scoped checks. Customer, restaurant, driver and admin positive paths were sampled. A route-by-route negative entitlement matrix remains open. [Routing rules](../../backend/src/main/java/com/tayyar/auth/IdentitySecurityConfiguration.java#L90-L159) · [Order access](../../backend/src/main/java/com/tayyar/order/OrderOperationsAccess.java) |
| Injection and browser rendering | Sampled JDBC queries use bound parameters and reviewed dynamic fragments are derived from defined choices. React renders sampled user text as text. No behavioral injection attempts were made. CSP, ingress policies and future sanitization boundaries require deployed verification. [Discovery query](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java#L110-L155) · [Production guidance](../production-hardening.md#L63-L83) |
| Request boundaries, uploads and outbound integrations | Spring rejects unknown JSON fields, multipart is disabled and request body bounds are configured. No server-side customer-controlled URL fetch or upload route appeared in the targeted source searches. Host egress, image layers and any future provider adapter remain outside this evidence. [Application configuration](../../backend/src/main/resources/application.properties#L19-L60) |
| Audit, secrets and visibility | Separate bootstrap credentials and immutable domain histories are present. Compose defaults are intended for local use. Production secrets, incident access, log retention and alert routing remain unverified. This audit performed no repository-history secret scan. [Environment template](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.env.example) · [Audit migration](../../backend/src/main/resources/db/migration/V15__create_admin_operations.sql#L1-L29) · [Deployment contract](../docker-deployment-readiness.md#L159-L172) |

Coverage here is targeted and does not replace the frontend and backend file ledgers. Advisory lookup was confined to published package/version metadata. Offensive tests, third-party probes, hidden deployment settings, and production data were outside the verification performed.
