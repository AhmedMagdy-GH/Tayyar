# Tayyar final engineering review

December 17, 2026 · Repository `AhmedMagdy-GH/Tayyar` · Local branch `fix/tayyar-integrated`

## Executive summary

The reviewed branch preserves Tayyar’s Spring/PostgreSQL modular monolith and React workspaces. Four previously open items now have verified local changes. Early customer cancellation and restaurant rejection void pending cash atomically, quote previews avoid the shared promotion write lock, mobile table styles have explicit ownership, and the packaged database migrator fails within a set lock budget. The review also updates the obsolete staff setup in the system smoke, documents a mixed-version release rehearsal, and proposes a data retention policy for owner approval.

The final backend package passed 69 unit and controller tests. All 252 integration methods across 21 classes passed on separate native PostgreSQL 18.6 databases. The normal Testcontainers gate failed at all 21 integration-class initializations because Docker was unavailable. The locked frontend passed lint, 150 tests in 25 files, TypeScript and a production build. Chromium verified the changed table behavior and exposed column headers at four viewport widths. The packaged application passed the synthetic HTTP system smoke through checkout, dispatch and cash collection. Clean and upgrade migrations and Terraform validation passed locally. CI execution for the exact local commits, container scans and live AWS readiness remain open.

## Git and scope

- The starting branch was `fix/tayyar-integrated` at `7b40571`. Its tracked working tree was clean and there were 20 untracked original audit artifacts. They remain untouched and untracked. A read-only `git ls-remote --symref origin HEAD 'refs/heads/fix/tayyar-integrated'` confirmed GitHub `main` at `e4a460e7afec4f502fb859bc106339f0f44f367a` and the integrated branch at `fcf117789bdafe5fbca5faa2300f165b7fedc985`. The initial local branch was 50 commits ahead with zero remote-only commits.
- Original audit `691c39985d4a8aad597256092204764ac794e04a` covered 502 tracked files. The original remediation range to `7b40571` contains 40 commits and 225 changed paths, with 9,048 lines added and 1,075 removed. Reviewed the original audit index and detailed findings, validation and coverage ledgers, verification, remediation tracker, identity plan, AWS plan and current scripts. Relied on the original coverage ledger for baseline inventory and independently examined current implementations and tests for the affected boundaries and risk areas. This review does not claim a fresh line-by-line read of every unchanged tracked path. [Original audit](audit-report.md) · [Validation](validated-audit-report.md) · [Coverage](coverage.md) · [Original verification](verification.md)
- Source, configuration, migrations, authorization and workflow review was defensive. Testing used synthetic data on loopback systems and mocked Terraform providers. GitHub access was read-only. No infrastructure, remote references or customer records were changed.

| Local change from this review | Commit |
| --- | --- |
| BE-08 early pending cash void and collectibility reporting | `d2ccd26` |
| FE-12 responsive table ownership | `6716f84` |
| BE-07 provisional promotion quote | `707599b` |
| DB-01 migration lock budget | `81663ce` |
| OPS-02 compatibility rehearsal | `1604f59` |
| DB-02 retention proposal | `0859ddb` |
| OPS-03 system smoke staff fixture follow-up | `cf62b0a` |

The prior 40 commits can be listed with `git log --reverse --format='%h %s' 691c399..7b40571`. The seven changes above bring the branch to 57 commits ahead before this report commit. The report commit adds the fifty-eighth. Repository status at publication can be checked using `git status --short --branch` and `git rev-list --left-right --count origin/fix/tayyar-integrated...HEAD`.

## Findings and implementation evidence

The table maps every original finding to current source/history evidence. Current suite outcomes appear below. Several prior findings share a fix with an explicitly related finding. An audit row marked locally implemented can still have hosted verification outstanding.

| Finding | Implementation and verification |
| --- | --- |
| BE-01 | `2c167ec`, `6089f51` add versioned administrator pre-dispatch cancellation and preserve ordinary transitions. `AdminOperationsIT` covers assignment and restaurant races, restoration and notification rollback. |
| BE-02 | `81ff1d5` adds bounded Admin branch preview and paged follow-up. `AdminOperationsIT` tests the 100/101 boundary and deny cases. |
| BE-03, QA-02 | `3ff00ce` separates exact receipt recovery from purchase admission. `CheckoutIT` covers replay, mismatched commands and rate limits. |
| BE-04 | `3ee88ac` reads revision and data from a consistent snapshot. `MenuIT`, `BranchesIT` and `ReviewsFavoritesIT` passed. |
| BE-05 | `4d1c6ee` records driver history only when provisioned. Admin and driver integration suites passed. |
| BE-06 | `336798f` provides operation-specific concurrency recovery. Checkout unit/controller and integration checks passed. |
| BE-07 | `707599b` reads promotion terms provisionally for quote and rechecks under lock at purchase. A PostgreSQL regression held a competing writer, allowed preview, showed purchase waiting and verified stale confirmation rollback. The last-slot race still allows just one redemption. Shared-code saturation, tail latency with realistic redemption history and pool occupancy remain measurement items. |
| BE-08 | `d2ccd26` implements the approved cash policy for future cancellations and rejections. The versioned order winner holds the write lock, eligible cash rows are locked and passed through existing payment rules and history. Restaurant notification failures roll back the full transaction. Collected and noncash records retain their original states. Repeats preserve the existing 409 contract and cannot append a second void. The reconciliation view and Admin support report collectible cash apart from the historical amount. The synthetic order fixture contained one `CANCELLED` and one `REJECTED` legacy pending row, each 180 EGP face value and zero collectible. Production counts require the authorized read-only query in the order operations guide. Existing data and promotion restoration were preserved. [Operations query](../order-operations.md) |
| BE-09 | `cce4ab9` shares checkout snapshot validation and normalizes optional address fields. `AddressesIT` and `CheckoutIT` passed. |
| BE-10 | Confirmed unbounded nested branch and grant results in the workspace and staff read models. Local scaled measurement supports a capacity follow-up. The product limit, acceptable payload and navigation contract need agreement before changing these existing APIs. |
| FE-01 | `31212b0` exposes authorized assigned-delivery failure and uncertain-response recovery. Admin integration and frontend suites passed. |
| FE-02 | `c828c03` updates address profile and delivery zone atomically. `AddressesIT` and frontend regression passed. |
| FE-03 | `8b8a222` provides a private driver completion receipt. Driver integration and frontend tests passed. |
| FE-04 | `7d2c482` retains the responsive checkout action and focused element through quote and placement. Checkout frontend regression passed. |
| FE-05 | `12dc335` handles failed delivery as terminal and stops polling. Tracking frontend regression passed. |
| FE-06 | `f8989b0` pages delivery zones and resolves saved selections independently. Discovery and frontend suites passed. |
| FE-07 | `0135d2c` uses a bounded customer-scoped favorite membership query. `ReviewsFavoritesIT` and frontend suites passed. |
| FE-08 | `38f556a` clamps favorites and notification pages after deletion/filter changes. Frontend regression passed. |
| FE-09 | `5d4b31b` adds account disclosure navigation and focus return. Frontend focus assertions passed. Physical mobile and screen reader verification are open. |
| FE-10 | `52cd9b7` recovers failed workspace loads and route renders. Boundary regressions passed. Staging must verify old asset availability across deployments. |
| FE-11 | `78d508c` uses the actual ETA minimum and removes the inert share control. Storefront tests passed. |
| FE-12 | `6716f84` scopes Owner tables and retains column headers in the accessibility tree. Baseline Chromium showed the unqualified Owner rules applied on the Admin route. After the change, direct Admin load, navigation from Owner, and independent table layout passed at 320, 390, 700 and 1150 CSS pixels. |
| FE-13 | `122e719` rebases menu overrides and asks for a decision on overlapping edits. Frontend tests passed. |
| FE-14 | `ad324b4` keeps branch and membership mutation failures next to the affected action. Frontend tests passed. |
| SEC-01 | `eb38d46` resolves original dependency advisories. Fresh npm, packaged runtime Maven and full resolved Maven application/test scans recorded zero matches in scope. One embedded Spring Boot tool remains unmapped. Maven build plugins and container bases need separate scanning. |
| SEC-02 | `1e449e5` requires invited mailbox ownership before staff access and revokes effective scope on required re-verification. Staff, restaurant, order and identity integrations passed. Live email delivery remains external. |
| SEC-03 | `fd94924` adds production WebAuthn and governed recovery. Administrator MFA integration and runtime permission checks passed locally with synthetic identities. Real privileged operator setup, actual authenticators and hosted recovery remain external. |
| SEC-04 | `0cadd37` uses configured parse/trust rules for ALB client identity and PostgreSQL-backed rate limits. Unit and native integration passed. Actual VPC ingress, ALB attributes and multiple-task behavior need live verification. |
| SEC-05, QA-04 | `8b2210a`, `fd94924` restrict application access to Flyway and offline MFA material. `BackendApplicationIT` covers migration and inherited/legacy grants. RDS ownership and roles remain operator checks. |
| DB-01 | `81663ce` bounds each Flyway migration lock and statement. PostgreSQL returned `55P03` on blocked V17, history remained V16 and a clean retry reached V25. Large-table traffic and cumulative release duration need staging measurement. |
| DB-02 | `0859ddb` records the inventory, data classification, storage and growth, proposed hold-aware schedule and approval workflow. Ahmed Magdy owns the decision. Automated changes and any new retention timetable remain pending. [Retention proposal](data-retention-policy.md) |
| DB-03 | `f5d24c4` enforces the selected discount amount in V21 and validates legacy rows in separate V22. Promotion and foundation integration passed. |
| PERF-01 | Exact totals, substring search and offset paging remain current. Short loopback samples exercise real endpoints. No product-approved performance threshold or representative selectivity and concurrency mix exists yet. Preserve the public pagination contract pending evidence. |
| OPS-01 | `4537d40`, `fdbf387`, `7b40571` implement digest-gated AWS release and bind staged verification to the revision and run. Terraform mocks validated. CI environments, live AWS configuration, restore and rollback remain external prerequisites. |
| OPS-02 | `1604f59` documents the staged gate. Compiled the historical enum sources and executed normal enum parsing. `fcf1177` rejected V17/V18 statuses and `691c399` rejected the V20 cancellation notification. Current readers accepted the tested values. A clean migration does not establish simultaneous old/new reader compatibility. Rehearse the exact deployed digest pair, controlled cutover if needed, and post-write rollback. |
| OPS-03, DOC-01 | `b54a4da` fixed quote confirmation and receipt replay. `cf62b0a` fixes the stale staff assumption exposed by the current packaged smoke. The updated smoke passed through scoped staff access, order and payment lifecycle and account administration. |
| QA-01, QA-03 | `d8f5e55`, `8fe7006` verify exact guard responses, stable side effects and bounded race workers. Checkout, cart and identity integration passed. |
| DOC-02, DOC-03 | `a7b328d`, `9895d88`, `d2ccd26` record the current migration endpoint and order/payment lifecycle. Package and smoke evidence matches the updated contracts. |
| IV-01, IV-02, IV-03, IV-04 | `f305e17`, `106e730`, `52e5fd7`, `994d2e8` fix authorized return paths, selected outlet status, shared unread count and rule identity. Associated frontend and applicable PostgreSQL suites passed. |

The historic tracker’s BE-08 policy question, FE-12 measurement-only status and statement that OPS-03 was fully current were true of earlier work and have been superseded here. The default installed frontend tree initially ran Vitest 3.2.7 even though the lockfile selected 5.1.2. The reported frontend results use a fresh offline install from the matching cache and lockfile. Native PostgreSQL integration results use a temporary connection adapter. Previous reports and this review retain the Docker gate as a separate failing result. Release reviewers must treat ‘implemented’ in prior docs as local evidence where live controls were never exercised. [Remediation tracker](remediation.md)

## Architecture and code quality

The backend’s HTTP controllers, application services, JDBC stores and read models give the modular monolith explicit boundaries. Version-checked writes, database constraints and per-command transactions keep state changes legible. `OrderFulfillment` and `PaymentFulfillment` restrict what dispatch needs to know. The checkout command owns the receipt boundary, the quote version binds authoritative pricing, and payment and order history use the same transition code as ordinary workflows. These are useful dependency-inversion and single-responsibility boundaries. The service code uses direct application and persistence abstractions where they already exist. There is no justification here for network boundaries or generic repositories.

The source import graph found top-level backend package cycles in `auth`/`user` and `notification`/`order`/`payment`/`restaurant`. These are source dependencies and do not establish circular Spring bean construction. Some edges carry common identity or transition types, others reflect cross-feature orchestration. If changes in these clusters repeatedly require coordinated deployments within the module, first narrow interfaces around identity lookup and transition/journal vocabulary. Moving packages merely to eliminate imports would provide little user benefit. The restaurant read model’s explicit domain interface is a sound pattern when a real direction problem arises. [Fulfillment boundary](../../backend/src/main/java/com/tayyar/order/OrderFulfillment.java) · [Restaurant read model](../../backend/src/main/java/com/tayyar/readmodel/restaurant/JdbcRestaurantOperationsReadModel.java)

Administrator MFA has explicit controller, passkey adapter, store, enrollment and recovery policies. `AdministratorMfaService` still coordinates email proof, challenge intent, key lifecycle, session upgrades and assisted recovery. That concentration raises the cost of testing a change in one workflow and verifying its transaction and freshness effects. When policy work next touches it, extract the recovery lifecycle as a cohesive collaborator and retain one orchestration path for privilege checks, session rotation and audit. Its size alone is insufficient justification. `StaffInvitationService` similarly owns onboarding choreography but already separates SQL and email transport. Provider delivery and retry behavior deserve a hosted test before considering a new asynchronous delivery mechanism. [Administrator MFA](../../backend/src/main/java/com/tayyar/auth/mfa/AdministratorMfaService.java) · [Staff invitations](../../backend/src/main/java/com/tayyar/restaurant/StaffInvitationService.java)

Frontend route-level code splitting and feature-local API adapters suit the role workspaces. A static scan of relative TypeScript imports and re-exports found no cycles across 100 production modules. Checkout uses a durable pending receipt and explicit review, and server state is reconciled on conflicting writes. Shared pagination, routes, error boundaries and query keys give cross-workspace behaviors a common place. Some Admin and restaurant pages still compose filters, queries and whole tables on long JSX lines. Driver views mix route decisions, lists and actions. The maintainable split is by action or independent query state when modified, as already demonstrated by the driver assignment form. Shared `ConfirmDialog` and payment/status renderers are preferable to new generic view frameworks. No dead-endpoint removal is justified by a static reference alone. [Frontend routes](../../frontend/src/app/App.tsx) · [Admin Orders](../../frontend/src/admin/OrdersPages.tsx) · [Driver workspace](../../frontend/src/driver/DriverApp.tsx)

Across DRY, KISS and YAGNI, repeated business-state decisions matter more than similar markup. The V25 collectibility view shares a single calculation between support and settlement consumers with legacy state visible. Reuse the current SQL eligibility for exact and deep discovery pages until measurements justify changing contracts. Runtime validation belongs at the API and database boundaries, especially where TypeScript generally verifies transport shapes only at compile time. Identity and payment paths deliberately use narrower enums and operation-specific errors. Error responses strip internal SQL/configuration details, and the cross-stack smoke exercises both expected rejections and normal responses.

## Security and production boundaries

- Current integration evidence covers account status/session revocation, CSRF and role checks, password-only administrator denial under MFA enforcement, challenge/recovery lifecycle, invitation accept/replay and scope, staff membership checks, per-user/branch access, concurrent checkout/dispatch and privileged rollback. The application requires WebAuthn user verification for privileged actions. Password-only sessions can reach enrollment and recovery entry points with restricted authorization and cannot use ordinary Admin APIs in the MFA profiles. [Security configuration](../../backend/src/main/java/com/tayyar/auth/IdentitySecurityConfiguration.java) · [Identity plan](identity-remediation-plan.md)
- The local simulated email provider is excluded from the production profile, and production requires configured credentials and sender. AWS source selects `production` for the workload. Production rejects insecure session cookie settings and requires the trusted proxy topology. The synthetic staff fixture exists only inside test data. These are source and local verification observations. Stage must confirm actual task profiles, HTTPS/cookie scope, WebAuthn origin and RP ID, genuine email delivery, independent credentials and assisted recovery before production. [Mail profile](../../backend/src/main/java/com/tayyar/email/EmailDeliveryConfiguration.java) · [AWS workload definitions](../../infra/aws/workloads.tf)
- Flyway uses a separate migration identity. Tests exercise runtime denial of Flyway history writes and offline privileged recovery access while preserving ordinary DML. RDS role ownership, TLS, security groups, scheme/forwarded header behavior, shared rate limiting across tasks, backup restore and secret access are external evidence. Never record tokens or recovery codes in staging evidence.
- GitHub workflows pin relevant actions by hash, declare permissions, and use protected environments and OIDC boundaries. The staged evidence ties approval and smoke to same revision, image digests and run attempt. Image vulnerability gates exist in source. A pattern-only Git scan found zero matching public-format AWS and GitHub tokens or private-key headers in tracked files and changed history lines. This is narrow coverage. Actual environment protections, OIDC trust, credential rotation, digest provenance, image scan output, comprehensive secret detection and runner controls remain open. [Release workflow](../../.github/workflows/aws-phased-release.yml) · [AWS operations](../aws-operations.md)

## Database and performance

V25 creates a reporting view. It does not rewrite historical rows. Checkout receipts remain immutable and tied to the original order, payment and consumed cart. Transaction and version checks preserve order/payment lifecycle, dispatch and promotion limits. V17/V18 hold strong DDL locks and older enums do not parse newly stored values. Separate a lock-budget rehearsal from an actual mixed-version rollout and recovery test. PostgreSQL constraint validation can scan whole tables. Keep applied migration checksums and consider staged constraints when future versions change large tables. [PostgreSQL ALTER TABLE](https://www.postgresql.org/docs/18/sql-altertable.html)

The promotion test establishes one specific concurrency improvement from MVCC and row-lock scope. Its quote read 10 EGP while a writer held 15 EGP uncommitted. A purchase using that draft waited, then returned a quote-reconfirmation conflict with no purchase or redemption. The existing capped promotion race validated one redemption. These checks give no representative traffic capacity claim.

The frontend build still warns about an approximately 559 kB minified entry chunk, around 170 kB gzip. Role workspaces stay lazy-loaded. Judge a narrower entry bundle against a measured user load budget and packaging cost. Current large-tenant and discovery measurements appear in the capacity evidence below. Explore bounded or seek pagination only when measured variance, launch cardinalities and UI requirements justify it.

### Local capacity evidence

`pwsh -File work/run-capacity.ps1` exercised the actual packaged API with 36 GETs per case, six concurrent lanes and one local PostgreSQL cluster. The fixture grew from 20 to 320 restaurants and 40 to 540 branches, including 200 extra branches and grants for one tenant. The original 5,000-branch attempt was stopped during fixture insertion. Two retries exposed missing deferred application-submission or owner prerequisites. The completed sample used valid ownership, submissions and grants with all constraints enabled.

| Endpoint | Relevant rows, baseline → scaled | Response bytes, baseline → scaled | p95 ms, baseline → scaled | p99 ms, baseline → scaled |
| --- | ---: | ---: | ---: | ---: |
| Owner context, branches for sampled tenant | 2 → 202 | 8,063 → 35,355 | 44.1 → 29.8 | 45.5 → 31.6 |
| Staff list, grants for sampled employee | 1 → 201 | 329 → 22,021 | 15.1 → 13.8 | 16.4 → 13.9 |
| Discovery page 0, eligible restaurant total | 20 → 320 | 5,192 → 4,918 | 20.9 → 14.6 | 26.2 → 14.9 |
| Discovery page 12, eligible restaurant total | 20 → 320 | 43 → 4,901 | 14.2 → 13.5 | 15.2 → 13.6 |

BE-10’s payload grows with nested grants and branches. The sample is too short and warm-cache dependent to infer a latency gain from the lower second-run p95 values. Page 12 was empty in the baseline and returned 20 items after scaling. For PERF-01, a representative `EXPLAIN (ANALYZE, BUFFERS, TIMING OFF)` of the scaled discovery query grouped all 320 eligible cards and considered 260 sorted rows for the deep page. The 20-row response used 27 shared-buffer hits in 1.305 ms of server execution on this host. The broad name filter left the menu fallback unexecuted. Forecast size, filters with realistic selectivity, cold reads, pool waits, large page tails, browser allocation, and mixed request traffic remain open. The observed sample did not justify altering the existing API contracts.

## Regression and verification commands

| Check | Exact command or invocation and result |
| --- | --- |
| Frontend dependency install | `npm.cmd ci --offline --no-audit --no-fund --cache C:\Users\DEATHX7\AppData\Local\npm-cache` in a fresh disposable frontend copy. Installed 278 packages using the current lockfile. The sandbox’s default cache lacked an exact package, and the existing installed tree used mismatched versions. |
| Frontend static checks and production build | `npm.cmd run lint`, `npm.cmd test`, `npm.cmd run build`. ESLint passed, 150 tests passed in 25 files, and `tsc --noEmit && vite build` passed. Vite emitted the existing entry chunk size warning and warnings about third-party `PURE` annotations. |
| Backend package and unit/controller tests | `.\mvnw.cmd -o -B "-DargLine=-javaagent:$agent" package`, where `$agent` is the locally resolved `mockito-core-5.23.0.jar`. 69 passed, zero failures, errors or skips. Backend compiler reported existing deprecations. The explicit Java agent runs the same Mockito mock maker. |
| Standard Docker gate | `.\mvnw.cmd -o -B "-DargLine=-javaagent:$agent" verify` against the configured, unchanged test source. Surefire passed 69. Failsafe stopped at 21 class initialization errors `Could not find a valid Docker environment`. No integration assertions ran under Docker. The CLI and default engine named pipe were absent. Windows reported a stopped `com.docker.service` and stopped Docker Desktop WSL registration. The registered installation directory was absent. No container build or Compose execution ran. |
| Independent native integration | Each isolated copy used `.\mvnw.cmd -o -B -DskipTests package` and then `.\mvnw.cmd -o -B "-Dit.test=$suite" "-DargLine=-javaagent:$agent" "-Dtayyar.native.test.url=jdbc:postgresql://127.0.0.1:45928/$db" org.apache.maven.plugins:maven-failsafe-plugin:3.5.6:integration-test org.apache.maven.plugins:maven-failsafe-plugin:3.5.6:verify`. Only the disposable connection adapter was substituted to point at a fresh, separate DB per suite; no tracked source or Docker gate was weakened. 252 passed in 21 suites, no failures, errors or skips. |
| Schema clean install and upgrades | `java -jar backend-0.0.1-SNAPSHOT.jar` with `SPRING_PROFILES_ACTIVE=migrate,container-migrate`, distinct migration/runtime users and PostgreSQL 18.6 loopback. `--spring.flyway.target=16` or `--spring.flyway.target=24` prepared upgrade starts. V17 timed out while an independent reader held `orders`, leaving V16 intact. Retry and clean install reached V25. The populated V24→V25 upgrade preserved 800 orders, 800 payments and 800 notifications. |
| Native logical restore | `pg_dump -h 127.0.0.1 -p 45928 -U tayyar_test_root -d review_orders --format=custom --file=synthetic-review.dump`, then `pg_restore -h 127.0.0.1 -p 45928 -U tayyar_test_root -d review_restore --exit-on-error synthetic-review.dump` to a fresh database. Runtime-role reads reconciled 37 orders, 38 payments, 45 payment history rows and both synthetic legacy buckets. This was a logical fixture restore. Live RDS PITR, required recovery times and archive deletion remain unverified. |
| HTTP system smoke / API contract | `./docs/audit/full-system-smoke.ps1 -Base http://127.0.0.1:18140/api/v1` against the current packaged API and a verified synthetic staff fixture. The first run exposed obsolete staff HTTP 201 handling and got HTTP 202 with an invitation. After correction explicit authorization, quote and replay, order prep, dispatch, duplicate version handling, delivery and payment, review, favorites, suspension/reactivation and restaurant approval all passed and emitted `AUDIT COMPLETE`. Controller and integration tests cover other contracts. |
| Browser accessibility and responsive behavior | `node work/table-browser.mjs` served the baseline and candidate bundles with role and order API fixtures on loopback. Chromium confirmed the original isolation defect and passed candidate checks for the Owner and Admin order tables at 320, 390, 700 and 1150 CSS pixels, including fresh and client route navigation and column headers from the browser accessibility tree. This sampled browser behavior. Physical mobile, full assistive-technology use and a complete audited WCAG run remain open. |
| Live local browser checkout | `pwsh -File work/run-browser-checkout.ps1` launched the package with the local profile and Chromium against the built frontend. At 390 CSS pixels, synthetic registration and cart/address setup used the actual API. UI sign-in, quote review, cash placement and confirmation passed. A separate API read confirmed `PLACED`, `CASH`, `PENDING` for the order shown. This run did not simulate production MFA or delivery of identity email. |
| Npm dependency scanning | `npm.cmd audit --json --cache 'C:\Users\DEATHX7\AppData\Local\npm-cache' --prefix frontend` returned zero advisories. |
| Backend dependency scanning | `python docs/audit/security-osv.py backend-0.0.1-SNAPSHOT.jar` matched 100 packaged dependency coordinates by checksum and returned no advisory matches for them. One embedded `spring-boot-jarmode-tools-4.1.3.jar` remained unmapped. Separate Maven `.\mvnw.cmd -o -B dependency:list -DoutputFile=maven-resolved-dependencies.txt` and OSV `querybatch` checked 160 resolved coordinates, including 46 test-scope entries, with zero advisory matches. Maven plugin dependencies and container operating systems were outside both scans. |
| Terraform and script static checks | `terraform -chdir=infra/aws validate`, `terraform -chdir=infra/aws test -no-color` and `terraform -chdir=infra/aws fmt -check -recursive` passed. All three mocked foundation plans passed. Git Bash `bash -n` and PowerShell AST parsing passed for authored AWS scripts. No AWS service calls or applies were required. |
| Release evidence guard | `bash infra/aws/tests/staging-evidence-test.sh` passed with synthetic release records and the locally available `jq`. The guard binds review and smoke to identical digests and workflow attempt and rejects mismatched or incomplete evidence. |
| Unrun environment checks | Testcontainers asserts, container image scans, hosted GitHub workflow at this SHA, production-matched physical WebAuthn/browser coverage, actual AWS plan/rollout, restore/rollback, public ingress, operational policies, and production data inventories. |

| Native suite | Passed | Native suite | Passed | Native suite | Passed |
| --- | ---: | --- | ---: | --- | ---: |
| AddressesIT | 16 | AdministratorMfaIT | 5 | AdminOperationsIT | 13 |
| BackendApplicationIT | 6 | BranchesIT | 14 | CartIT | 18 |
| CheckoutIT | 30 | DeliveryZonesIT | 13 | DiscoveryIT | 17 |
| DriverOperationsIT | 16 | IdentityIT | 13 | MenuIT | 16 |
| NotificationsIT | 4 | ObservabilityIT | 3 | OrderOperationsIT | 19 |
| OrderPaymentFoundationIT | 13 | PromotionsIT | 4 | ReadinessFailureIT | 1 |
| RestaurantOperationsIT | 8 | RestaurantsIT | 15 | ReviewsFavoritesIT | 8 |

Tests exercise real transactions, locks and API boundaries in PostgreSQL. The added regressions cover references, amounts, actor/reason/timestamp evidence and losing races rather than HTTP statuses alone. The long shared fixture-heavy integration classes make failures slower to isolate. Continue asserting request-specific error codes and rollback effects, using bounded waits and a fresh DB per suite. The smoke is intentionally synthetic and complements the broader method-level integration tests.

## Scores and readiness

Each category has five criteria. Each criterion is worth two points, with two for clear implementation and adequate evidence, one for partial coverage or an important limitation, and zero when absent or unverified. Points measure current engineering evidence and capability, not a release percentage.

| Category | Score | Criteria and points |
| --- | ---: | --- |
| Architecture | 8/10 | Feature ownership 2, deployment simplicity 2, explicit boundaries 2, dependency direction 1, workflow cohesion 1. |
| Frontend | 8/10 | Role routing and query ownership 2, error and uncertain-state recovery 2, contracts and build 2, accessibility breadth 1, delivery and bundle performance 1. |
| Backend | 9/10 | API guards and typed states 2, transaction boundaries 2, race and replay behavior 2, persistence layering 2, complexity of identity orchestration 1. |
| SOLID and maintainability | 8/10 | Feature and responsibility ownership 2, reuse of business rules 2, source readability 1, bounded dependencies 1, appropriate simplicity of architecture 2. |
| Security | 8/10 | Auth/authorization design 2, tenant and role isolation 2, privileged identity implementation 2, dependency/image assurance 1, hosted enforcement evidence 1. |
| Database | 9/10 | Invariants and history 2, clean and populated upgrades 2, runtime privileges 2, transaction and lock verification 2, production lifecycle and load 1. |
| Performance | 6/10 | Query/lock analysis 2, deterministic concurrency 2, synthetic load breadth 1, query/render budget 1, representative production capacity 0. |
| QA and verification | 8/10 | Unit/controller checks 2, PostgreSQL regression 2, frontend lint/test/build 2, real container gate 1, breadth of browser and release testing 1. |
| Deployment and recovery | 5/10 | Infrastructure definitions and mocked verification 2, artifact/environment gating 2, rollback/planning and observability 1, staging deployment evidence 0, live restore and RTO/RPO 0. |

| Readiness | Judgment |
| --- | --- |
| Local engineering | Verified for the changes, fresh lockfile builds, synthetic PostgreSQL and packaged application. Named product, capacity and environment decisions remain open. |
| CI | Host-independent gates are present. Native checks passed locally, and the exact branch requires a green Linux job with Docker and the configured image scans. |
| Staging | Candidate for a controlled staging rehearsal after the approved infrastructure, verified sender, privileged identities, synthetic fixtures and protected environments are available. |
| Production | Blocked pending exact digest staging evidence, tested ingress and identity, healthy mixed-version or controlled cutover, verified rollback and restore, region decisions, and user release authorization. |

## Next actions and ownership

1. Product Owner Ahmed Magdy should review the draft retention timetable and lifecycle design with legal, privacy and finance, including the disputed-order window, expiry/replay contract and backup duties. Use the approved historical cash aggregate for reconciliation after an authorized operator can query the target environment. Existing historical rows require separate approval before any change.
2. Run the configured Docker Testcontainers gate and image scans against the exact candidate digests. Bring the remaining packaged tool, Maven build-plugin dependencies and comprehensive repository/CI secret scanning into the release evidence.
3. In staging, record real approval controls, verified mail delivery, physical authenticator independence, recovery and RDS grants. Verify actual ALB headers and network isolation, shared throttles, controlled mixed-version compatibility with existing sessions, rollback within target and PostgreSQL restore within target RPO/RTO.
4. Agree forecast cardinalities and latency budgets for shared-code checkout, large tenants, discovery and Admin. Measure against projected usage and choose pagination or profile/lookup changes if the evidence warrants the contract work. Recheck changed UI with keyboard, physical mobile and assistive technology, including zoom and old asset availability during rehearsal.
