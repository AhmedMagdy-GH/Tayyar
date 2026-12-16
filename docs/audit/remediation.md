# Tayyar remediation tracker

**Started December 16, 2026.** Audited baseline 691c39985d4a8aad597256092204764ac794e04a on fix/tayyar-integrated. The tracked working tree initially matched HEAD. The local origin tracking ref was fcf1177, with ten local commits and no remote-tracking commits ahead. A read-only remote check confirmed fcf117789bdafe5fbca5faa2300f165b7fedc985. The original untracked audit artifacts remain intact.

Use the dispositions and source evidence in [the independent validation](validated-audit-report.md) and the companion [audit index](audit-report.md). Confirm behavior on the current parent before editing. A completed row records specific verification and corresponds to an isolated local commit. Duplicates travel with their owning finding. Conditional risks require evidence before any design is committed.

## Sequence and acceptance

| Batch | Findings | Acceptance and status |
| --- | --- | --- |
| Baseline | OPS-03 and DOC-01 | Verified in isolated PostgreSQL 18.6. The smoke checks quote confirmation, identical receipt replay, stale cart rejection under a new key, and the full checkout through dispatch and cash collection journey. |
| Baseline | QA-01 | Verified exact guard codes, approved quote controls, unchanged side effects, and earlier-writer conflicts. All 25 CheckoutIT methods passed on a fresh native PostgreSQL 18.6 database with only the Testcontainers connection adapter replaced in a disposable checkout. |
| Baseline | QA-03 | Cart races and concurrent registration now use request and future deadlines and guaranteed executor cleanup. A test forces one worker to fail and verifies the other is released. CartIT and IdentityIT passed in the patched native PostgreSQL verification. |
| Release operation | FE-01 | Implemented using the existing assigned-delivery command and authorization. Requires current versions, reason, and explicit no-cash confirmation. Refetches on uncertain outcomes and prevents another submission until unresolved state can be reloaded. Frontend lint, 124 tests, TypeScript and production build passed. Real-browser verification of the new dialog remains open. |
| Release operation | BE-01 and BE-08 | Approved for Admin only, with no active assignment. Preserve historic records, void only pending cash, restore eligible promotion usage exactly once, and notify customer and restaurant atomically. Collected payments require separate financial recovery. No policy change for early customer or restaurant cancellation. Locally verified: 60 unit/controller tests and 52 integration methods on a fresh native PostgreSQL 18.6 database using the disposable connection adapter. Clean V20 and populated V19-to-V20 migrations passed, preserving counts of 800 orders, 800 payments, 10 assignments and 800 notifications. BE-08 remains a reporting-policy question for existing early cancellation paths. |
| Privileged identity | SEC-02, SEC-03 | Approved Resend-backed 24-hour single-use invitations and migration of unverified staff to restricted access. Approved backend WebAuthn with two authenticators in production, operator bootstrap, tightly scoped recovery, and dual authorization for assisted recovery. |
| Dependencies | SEC-01 | Updated Spring Boot to 4.1.3 and the Tomcat family to 11.0.30. The packaged OSV scan found no matches across 97 mapped runtime coordinates. The embedded Spring Boot tools JAR was unmapped. Refreshed npm dependencies within compatible ranges and upgraded Vitest to 5.1.2. A clean install reported zero npm advisories, and frontend lint, 124 tests and build passed. The patched backend passed 64 unit/controller and 68 native PostgreSQL integration methods. Image and build/test scanner coverage stays open. |
| Trusted ingress | SEC-04 | Implemented the production ALB client identity policy and retained PostgreSQL shared limits. Verified 64 unit/controller tests and 24 PostgreSQL integration methods locally, including two limiter instances racing on the same bucket. Actual staging ALB attributes, network ingress enforcement, and multi-task behavior remain open. |
| Deployment | OPS-01, OPS-02 and DB-01 | Plan trusted ingress, mixed-version migration gates, rollback and restore rehearsals. Approved design uses AWS ALB append mode, ECS Fargate, RDS PostgreSQL, Terraform and GitHub Actions. Proposed Frankfurt region awaits cost and residency approval. Targets are 4-hour RTO, 15-minute RPO and 15-minute application rollback. Provisioning and staging verification remain open. Keep runtime inference separate from staging evidence. |
| DB privilege and integrity | SEC-05 with QA-04, DB-03 | Verify real bootstrap grants and preserve required business DML. Validate promotion constraints before any database change, and keep applied migration checksums stable. |
| Customer and driver transaction recovery | BE-03 with QA-02, BE-09, FE-02, FE-03 | Prove receipt access at quota, quote and saved-address parity, persistence after partial failure, and payment status after uncertain responses. Obtain API compatibility approval for contract-altering changes. |
| Backend correctness | BE-05 | Provisioning records history only for an actual insert. Active duplicate still returns conflict and missing or ineligible users return not found. The regression suspends a previously provisioned driver and confirms the history stays unchanged. Native AdminOperationsIT and DriverOperationsIT passed all 28 methods. |
| Backend correctness | BE-02, BE-04, BE-06 | Cover large valid restaurant overviews, coherent read snapshots and accurate cross-feature errors. |
| Order tracking | FE-05 | One exhaustive order status record now controls tone and polling. A simulated live transition verifies the failed reason, VOIDED cash and no further polling. Targeted tracking and checkout frontend suite passed all 17 tests on patched dependencies. |
| Frontend correctness | FE-06 through FE-08, FE-13, FE-14, IV-01 through IV-04 | Verify pagination boundaries and selection identity, stale draft reconciliation, mutation feedback, role-aware returns, branch availability, notifications and zone rule labels. |
| Frontend interaction | FE-04, FE-09, FE-10, FE-11 | Use the current checkout action, accessible keyboard/focus behavior, render-error recovery and supported discovery facts. |
| Runbook and architecture | DOC-02, DOC-03 | Update live instructions. Introduce feature boundaries only with changes that demonstrate distinct responsibilities and preserve business transactions. |
| Measure or decide | BE-07, BE-10, FE-12, DB-02, PERF-01 | Require mixed traffic, large-tenant, computed CSS or retention policy evidence as appropriate. |

## Environment and decisions

- Docker CLI and Windows service are absent in the default environment. WSL discovery returned access denied. CI already requires Docker before Maven verify. The installed PostgreSQL 18 supports a separate native synthetic baseline. Docker-backed assertions remain a separate result.
- Existing assigned delivery recovery retains the current Admin role and backend guards. The newly approved workstreams remain implementation tasks. Production provisioning and deployment still require separate approval.
- Work stays local. No push, merge, destructive database command or deployment is authorized.

## Baseline results

- Frontend lint, 121 tests, TypeScript and Vite production build passed. The existing 543.34 kB minified entry warning remains.
- Maven verify compiled and passed 60 unit and controller tests. Failsafe reported 20 class initialization errors because Docker was unavailable. Integration methods did not execute in that run.
- Separate native loopback verification passed V1–V19 clean migration, populated V16–V19 upgrade, app readiness with distinct runtime and migrator identities, and the repaired PowerShell smoke. The current smoke evidence is in the local ignored remediation-smoke-verified.log.
- The pre-update npm baseline counted 19 package entries, including development and propagated entries. The updated candidate returned zero. Advisory applicability and container exposure require separate evidence.
