# Tayyar release candidate review

December 18, 2026 · `AhmedMagdy-GH/Tayyar` · `fix/tayyar-integrated`

## Executive summary

The local candidate is prepared for GitHub pull request review. The modular Spring Boot and PostgreSQL backend and React frontend retain their existing contracts and business rules. This phase fixes a large-tenant staff navigation and rendering defect, establishes coherent staff read snapshots, extracts the privileged recovery workflow, reduces initial JavaScript delivery, removes session material from benchmark artifacts, patches the unprivileged NGINX image and secures the Maven plugin classpaths used by the build. The accepted retention design remains test-only. All runtime retention and lifecycle operations require separate production approval.

The candidate passed 69 backend unit/controller tests, 261 native PostgreSQL integration methods in 22 isolated databases, 153 frontend tests in 25 files, 2 summary exporter tests, a packaged HTTP system smoke, Chromium checkout and four responsive/accessibility layout checks. ESLint, TypeScript, the production build, Maven packaging and three mocked Terraform plans passed. The standard Maven verify gate still reports 22 Testcontainers initialization errors because Docker is unavailable on this host. The release image vulnerability gate also remains open. The replacement frontend runtime base has no critical findings and still has 20 high findings. Hosted CI, deployment, rollback, recovery and physical identity controls require additional evidence.

**Disposition** — locally verified and ready for authorized GitHub integration review. CI, staging and production approval remain pending the gates listed below.

## 1. Scope, Git and atomic changes

The starting revision was `5c3adde` (approved retention development design), 59 commits ahead of the integrated remote branch. The preceding [final engineering review](final-engineering-review.md) describes the original audited revision `691c39985d4a8aad597256092204764ac794e04a`, the complete finding inventory and earlier remediation. This follow-up re-examined the affected identity, staff, frontend routes, security, build and release boundaries against the current code and ran the full locally available regression suite.

Read-only GitHub reference verification on December 18 returned `main` at `e4a460e7afec4f502fb859bc106339f0f44f367a` and `fix/tayyar-integrated` at `fcf117789bdafe5fbca5faa2300f165b7fedc985`. The parent of this report is `30037c9`, 67 local-only commits ahead of the integrated branch and 90 ahead of `origin/main`, with no remote-only commits. This documentation commit adds one. The final status is reproducible using `git status --short --branch` and `git rev-list --left-right --count origin/fix/tayyar-integrated...HEAD`. The earlier 20 untracked original audit files were reviewed, scanned and committed without editing their content, repairing links to the baseline audit. The working tree is clean on publication. The preserved historical Markdown includes intentional hard-line breaks and terminal blank lines reported by a whole-range `git diff --check`. New implementation commits passed that check.

| Commit | Scope and evidence |
| --- | --- |
| `f7b1495` | Staff and branch pagination, bounded assignment matrix, page clamp, contextual mutation errors, 101-record regression. |
| `6a9eb1d` | Lazy customer/account and privileged routes with regression for checkout admission and lazy error fallback. |
| `fb76c84` | Administrator MFA and recovery separation, shared guards, tokens, settings, mail, and recovery approver authorization regression. |
| `742e45e` | Consistent staff count, membership and grant snapshot under concurrent removal. Regression reproduced the previous failure. |
| `4b410a0` | Sanitize k6 summaries and historic result files, suppress credential/body logging, retain summary metrics, test exporter in CI. |
| `5776a13` | Digest-pin NGINX 1.30.7 unprivileged maintenance release after four critical base-image findings were verified fixed. |
| `30719f7` | Track original audit reports, coverage, scanner results and verification references. |
| `30037c9` | Patch Maven clean, compile, resources, dependency prefetch and Boot packaging plugin dependencies. Actual plugin classpath rescan and byte-identical application payload. |
| This report | Release candidate evidence, updated tracker and PR preparation. |

No remote reference, pull request, hosted environment or production record was changed. All verification used synthetic data, disposable work directories and loopback services. The isolated PostgreSQL service was stopped after the test run with its data directory preserved.

## 2. Architecture, SOLID and maintainability

### Backend

- The modular monolith keeps HTTP entry points, business applications, read models and JDBC stores under their respective domains. Checkout owns durable receipt authority, order and payment fulfillments constrain dispatch dependencies, and the shared settlement view centralizes collectibility. Domain and database constraints remain the authoritative write boundaries. The import clusters identified previously (`auth`/`user` and `notification`/`order`/`payment`/`restaurant`) still warrant attention when their contracts evolve, but source imports do not demonstrate circular Spring bean creation. Production and local application contexts start, and the integration suite exercises their dependency graph.
- Administrator recovery required a separate lifecycle because it has its own authorization policy, independent approvers, expiry, locking, code consumption, audit and outbound messages. `AdministratorRecoveryService` now owns that lifecycle. Package-private access, mail, settings and token collaborators share existing security logic with the enrollment/sign-in service. `AdministratorMfaService` went from 436 to 292 lines as a consequence of separating responsibilities. The new services use the same profile, transaction template, user and MFA store, and retained protected controller contract. The recovery integration covers a fresh administrator without configured responsibility, configured independent approvers, single-use authorization, rejection of self-approval, and the preexisting enrollment/revocation behavior.
- Staff list reads previously used ordinary read-committed snapshots across multiple statements. A concurrent membership removal could return total 1 and zero staff. A two-session regression paused after the count, removed the member through another authorized owner session and released the reader. The old implementation returned zero items in the supposed page. With read-only `REPEATABLE_READ`, the page retains the original member and grant while a subsequent request returns zero. Tenant/role permissions, the default page contract and writes remain intact.
- The staff invitation service already separates repository and delivery transport. Real mail delivery, retry and provider behavior remain the basis for future asynchronous delivery decisions. The cross-feature orchestration in delivery and order is guarded by existing transaction and transition interfaces. No further structural change is justified by file size or static imports alone. Existing shared error mapping, version guards and model constraints remain reusable across modules.

### Frontend

- `StaffManagementPage` previously requested only the first 100 staff and branches. It now uses the existing page APIs independently, scopes query identity by page and size, clamps after removal, and keeps per-member errors beside the relevant assignment action. Each page holds up to 20 staff and 20 branches. The invitation panel remains an independent responsibility. The regression navigates past the 100-record boundary, reaches record 101, submits the displayed branch version, and clamps after the last record is removed.
- `App.tsx` now loads the account and less common role/customer page modules on route demand, repeating the established lazy-workspace pattern. Existing role guards and checkout state remain in the route owner, existing Suspense and route error boundaries handle loading/failure, and the regression confirms the protected checkout entry. Existing query keys, shared dialogs, semantic status components and error handling continue to be the contract surface for features.
- Remaining long operations pages combine data, forms and markup. They should be split along genuinely independent actions or query state when an affected workflow warrants it. Browser verification confirmed current responsive table isolation and accessible column headers. Full keyboard, assistive technology, dynamic contrast and production asset-retention verification remain outstanding.

## 3. Performance and scaling evidence

| Measure | Baseline | Candidate | Improvement |
| --- | ---: | ---: | ---: |
| Initial static JavaScript entry (Vite minified output) | 559.33 kB | 371.11 kB | 33.7% smaller |
| Initial entry gzip (Vite) | 170.45 kB | 115.32 kB | 32.3% smaller |
| Maximum rendered staff/branch checkboxes with large tenant | 100 × 100 = 10,000 potential | 20 × 20 = 400 observed in test | 96% lower upper bound |
| Reach to record 101 | No navigation with previous first-page client | Both independent page controls tested at 101 | Previously inaccessible records reachable |

Both production builds used the same locked dependencies. The initial static manifest closure contains the 371,112-byte candidate entry. Lazy-loading transfers additional code upon entry to the selected route. Static dependency analysis of checkout totals approximately 473,136 bytes including the entry and route dependencies. This is a transfer-size measurement and the initial chunk-size warning no longer appears. No network latency or production throughput improvement is inferred from bundle size. The matrix result measures rendered assignment control count, not real user latency.

BE-10 remains partly open at the server response level. The independent earlier HTTP measurement showed staff nested grants increasing from 329 to 22,021 bytes at 1 versus 201 grants, and owner context from 8,063 to 35,355 bytes at 2 versus 202 tenant branches. Paging the client reduces staff and branch records and the rendered matrix, while the API still returns nested grants and context branches. A filtered grant projection or paged context requires a deliberate compatibility contract and validation of realistic tenant cardinalities. The previous scaled 320-restaurant/540-branch discovery sample and query plan establish growth, with 1.305 ms server execution on the sampled deep page. PERF-01 remains locally measured with representative launch budgets, mixed traffic, p95/p99, cold-cache latency, shared-promotion contention and pool occupancy outstanding. [Earlier capacity evidence](final-engineering-review.md#local-capacity-evidence)

## 4. Security verification

### Authentication, isolation and operational boundaries

The full native tests and HTTP smoke cover password/session/CSRF checks, role denial, invitation ownership, verification epochs, tenant/branch scope, concurrent transaction winners, payment side effects, admin MFA and governed recovery. The extracted recovery workflow retains production/admin-mfa profiles and fresh approval checks. Existing source and native database tests enforce restricted runtime migration and offline recovery access. Local simulated email is profile-restricted, and synthetic fixture setup is outside production packaging. Hosted HTTPS, proxy trust, ALB/network restrictions, actual session/cookie behavior, distributed rate limiting, genuine email delivery, physical authenticator independence, protected GitHub environment configuration, OIDC and disaster recovery remain unverified on the real environment. The existing staging evidence guard still requires matching revision, digests and approval/smoke attempt.

### Repository secrets

Gitleaks v8.30.1 (verified release checksum) scanned all local Git history before the new commits and reported 266 `generic-api-key` matches, comprising 135 in `4085f115e983732cc72658ae699dafd583d1edae` and 131 in `534a1fed338249f6d5797a6d6adecc153ba6ae93`. Triage traced all matches to synthetic k6 session token values in benchmark `setup_data`. Across 35 current result files, the removed setup records contained 276 session cookies and 276 CSRF tokens. The original benchmark metrics and other JSON values were compared structurally and were preserved. The new allowlisted summary exporter retains legacy numeric metrics, group/check data and threshold interpretation. It omits setup payloads and sensitive response-body logging. The scan of the tracked candidate tree and a separate scan of `load-tests` reported zero leaks. Historical commits still contain the synthetic session material. Any future remote history rewriting requires an explicit separately reviewed decision. No token values are reproduced in this report. [Gitleaks](https://github.com/gitleaks/gitleaks) · [k6 summary API](https://grafana.com/docs/k6/latest/results-output/end-of-test/custom-summary/)

### Dependency and supply-chain scans

| Scan scope | Result |
| --- | --- |
| Locked frontend npm audit | 0 information, low, moderate, high or critical advisories. |
| Packaged Maven runtime | 100 checksum-mapped coordinates, zero OSV matches. The previously unmapped `spring-boot-jarmode-tools-4.1.3.jar` matched the published Maven Central artifact by SHA-256 and also returned zero. Total 101. |
| Full resolved Maven application/test dependencies | 160 coordinates including 46 test-scope entries, zero OSV matches. |
| Maven plugin inventory before fixes | 208 unique resolved coordinates, 24 affected coordinates and 44 advisory-coordinate pairs. Includes the inherited site, install and deploy plugins outside the tested application-build lifecycle. |
| Actual Maven clean/package, dependency prefetch and verify classpaths after fixes | 105 unique included coordinates across eight plugins, zero OSV matches. Effective classpaths were extracted from the actual Maven debug realm logs. |

The active build classpaths contained vulnerable Plexus Utils, Commons IO, Commons Lang and Commons BeanUtils versions. The POM pins compatible fixed versions within the respective Maven plugin dependency sets. Clean/package and the Docker builder's dependency-prefetch goal completed successfully. The 69 unit/controller tests passed again and all 611 packaged application class, resource and nested library entries were byte-identical before and after the build-only patch. The broader original inventory still identifies exposure from the inherited, unused site/install/deploy plugin goals and should be revisited if those goals become part of the release process. Actual image scanning independently identifies a Maven base image Guava finding. [Plexus advisory](https://github.com/advisories/GHSA-6fmv-xxpf-w3cw) · [Commons IO advisory](https://github.com/advisories/GHSA-78wr-2p64-hpwj) · [Commons Lang advisory](https://github.com/advisories/GHSA-j288-q9x7-2f5v) · [BeanUtils advisory](https://github.com/advisories/GHSA-wxr5-93ph-8wr9)

### Pinned public base images

Trivy v0.77.0 (verified release checksum) queried public OCI images using Linux AMD64 and HIGH/CRITICAL severity on December 18. This measures image contents at pinned digests using a fresh vulnerability database. Docker engine access is unnecessary for remote scans, but the final built application image still requires a separate scan and runtime test.

| Base | Critical | High | Status |
| --- | ---: | ---: | --- |
| Maven 3.9.16 Temurin 21 builder | 0 | 11 | Ubuntu package findings and one Guava finding. Build-environment remediation and exact builder validation pending. |
| Eclipse Temurin 21 JRE Jammy runtime | 0 | 0 | Scanned pinned base. Final backend image scan pending. |
| Node 24 Bookworm slim builder | 1 | 49 | Critical `CVE-2023-45853` in Debian zlib flagged `will_not_fix` by distro source. The current public tag resolves to the same digest. Builder alternatives require compatible clean-lockfile/container verification. |
| Previous NGINX 1.30.6 Alpine runtime | 4 | 22 | `CVE-2026-113425`, `CVE-2026-121810`, `CVE-2026-123007` and `CVE-2026-123633`, plus other findings. |
| Candidate NGINX 1.30.7 Alpine runtime | 0 | 20 | Four critical and two high NGINX findings eliminated in the scanned replacement. Remaining package findings include BusyBox, OpenSSL and libxml2. |

The replacement is `nginx/nginx-unprivileged:1.30.7-alpine@sha256:0c53a1f2890c3526bfd201440f0fd3970e5b78f80630f58284aad0d34b5ec7bd`. OCI metadata confirms the existing unprivileged UID 101, port 8080, entrypoint and command. The frontend Dockerfile retains the same site configuration and build output path. The image has not been built or started locally. The existing release workflow rejects HIGH and CRITICAL findings on the final image with no exception switch. The remaining frontend runtime high findings are therefore a concrete release preflight blocker unless cleared by a validated compatible image or an explicitly approved, evidence-based risk disposition consistent with organizational release policy. No scanner gate has been weakened. [Trivy documentation](https://trivy.dev/docs/latest/)

## 5. Database, retention and business invariants

The backend resources and runtime migrations still end at V25. The produced JAR has no retention prototype fixture. The full checkout suite includes the permanent receipt replay case after eight years and rejection of a consumed key attempting a new order. All seven retention prototype tests passed again on isolated PostgreSQL. The approved development/staging design, holds, dry run, bounded processing, privilege restrictions, archive verification, audit and restore suppression remain in the existing test-only artifacts. All runtime deletion, archival and redaction remains disabled pending separate commercial policy and implementation approval. The earlier schema upgrade and native restore evidence belongs to the previous review, and this phase additionally migrated a clean packaged local database to V25 for the smoke. Historical records, payment amounts and promotion restoration policies have been preserved. Commercial legal, privacy and financial review and production activation remain open. [Retention policy](data-retention-policy.md) · [Design](data-retention-design.md) · [Earlier V24-to-V25 migration and restore evidence](final-engineering-review.md)

BE-08 remains locally implemented for future early cancellation and rejection with audited pending cash voids. Already collected payments and historical rows retain their original records. Production historical cancelled/rejected pending-payment counts require an authorized read-only target query in the operations guide. [Orders and reconciliation](../order-operations.md)

## 6. Verification ledger

| Check | Command or method | Result |
| --- | --- | --- |
| Frontend install | `npm ci --offline --no-audit --no-fund` using the matching lockfile/cache in a disposable directory | Pass |
| Frontend lint, tests and production output | `npm run lint`, `npm test`, `npm run build` (TypeScript and Vite) | Pass, 153 tests in 25 files, zero failed |
| Summary exporter | `node --test load-tests/summary.test.mjs`, pinned `k6 0.57.0 run --vus 1 --iterations 1` on a synthetic setup/group/rate fixture | Pass, 2 tests and an actual k6 run. Metric values, check and threshold retained, synthetic markers absent |
| Backend package and unit/controller | `mvnw.cmd -o -B -DargLine=-javaagent:<mockito-core-5.23.0.jar> package` and patched build `clean package` with a task-local Maven cache | Pass, 69 tests, no failures, errors or skips. 611-entry packaged application payload identical |
| Standard Testcontainers gate, exact patched build | `mvnw.cmd -o -B -DargLine=-javaagent:<mockito-core-5.23.0.jar> verify` | Surefire 69 passed. Failsafe 22 class initialization errors, no integration assertions ran under Docker |
| Native PostgreSQL integration | Fresh PostgreSQL 18.6 per class on loopback, disposable connection adapter only. `mvnw.cmd -o -B -Dit.test=<class> -DargLine=-javaagent:<mockito-core-5.23.0.jar> -Dtayyar.native.test.url=jdbc:postgresql://127.0.0.1:45932/<db> org.apache.maven.plugins:maven-failsafe-plugin:3.5.6:integration-test org.apache.maven.plugins:maven-failsafe-plugin:3.5.6:verify` | Pass, 261 methods across 22 classes, zero failures/errors/skips. The application code, assertions and tracked Testcontainers gate are unchanged by the disposable adapter |
| Staff snapshot negative control | New race regression with previous staff service at `5c3adde` in a disposable copy | Expected failure, original member count expected 1 and observed 0 after concurrent removal. Patched suite passes |
| Packaged clean install and HTTP contract | `java -jar backend-0.0.1-SNAPSHOT.jar` with profiles `migrate,container-migrate`, fresh synthetic PostgreSQL and separate runtime/migrator roles. Then `docs/audit/full-system-smoke.ps1 -Base http://127.0.0.1:18140/api/v1` | Pass, clean V25, full smoke emitted `AUDIT COMPLETE` through checkout, replay, stale version, scoped staff, dispatch, cash collection, account and restaurant administration |
| Real Chromium checkout | Local production frontend build with packaged HTTP API, 390 CSS pixels | Pass, sign-in, quote, cash placement and confirmation. Persisted API status `PLACED`, `CASH`, `PENDING` |
| Responsive/accessibility sample | Chromium with synthetic Owner/Admin API fixtures, current built frontend, 320/390/700/1150 CSS pixels | Pass, direct and client navigation, independent table styling and accessibility-tree column headers at each width |
| Terraform | `terraform -chdir=infra/aws fmt -check -recursive`, `validate -no-color`, `test -no-color` | Pass, 3 mocked plans. No cloud calls or resource provisioning |
| Security | `npm audit --json`, OSV `querybatch` on coordinates, Gitleaks `git --redact=100 --log-opts=--all --full-history`, `gitleaks dir` on exact tracked archive, Trivy `image --image-src remote --severity HIGH,CRITICAL --platform linux/amd64` | Completed in described scopes. Current tracked tree no secret findings. Remaining base image findings stated above |

Native PostgreSQL methods, each on its own isolated fresh database:

| Suite | Passed | Suite | Passed |
| --- | ---: | --- | ---: |
| AddressesIT | 16 | AdministratorMfaIT | 5 |
| AdminOperationsIT | 13 | BackendApplicationIT | 6 |
| BranchesIT | 14 | CartIT | 18 |
| CheckoutIT | 31 | DeliveryZonesIT | 13 |
| DiscoveryIT | 17 | DriverOperationsIT | 16 |
| IdentityIT | 13 | MenuIT | 16 |
| NotificationsIT | 4 | ObservabilityIT | 3 |
| OrderOperationsIT | 19 | OrderPaymentFoundationIT | 13 |
| PromotionsIT | 4 | ReadinessFailureIT | 1 |
| RestaurantOperationsIT | 9 | RestaurantsIT | 15 |
| RetentionDesignIT | 7 | ReviewsFavoritesIT | 8 |
| **Total** | **261** | **Failures/errors/skips** | **0/0/0** |

Docker diagnosis shows the `docker` command absent from PATH, no reachable default engine, and previous discovery of a stopped Desktop service and WSL registration with its registered installation directory absent. Installation or system-wide changes were outside this local task. Testcontainers gates and CI Docker prerequisite were left intact. The normal execution is reported as failed due to the missing Docker environment. Native tests supplement that gate. Final application Docker builds, Compose smoke, final image scans and Linux Testcontainers assertions remain unrun.

## 7. Remaining findings, blockers and readiness

| Finding or area | Disposition and next evidence needed |
| --- | --- |
| BE-10 | Client pagination and consistent read snapshot locally implemented. Nested grant/context payload scaling remains partially open. Forecast tenant cardinalities, bounded projection/API compatibility and measured p95/p99 before imposing contract limits. |
| PERF-01 | Frontend delivery and DOM bounds improved, previous query/lock evidence retained. Representative staged capacity, mixed reads/writes and load thresholds remain required. |
| SEC-01 / supply chain | Runtime application/test, actual build classpath and current secret scan clean in scope. Remaining frontend runtime HIGH and builder image findings, inherited dormant Maven goals, full final image scans and hosted preflight gate are open. Historical synthetic session scan findings require reviewer disposition. |
| SEC-02 / SEC-03 | Local invitation and MFA/regressions verified. Staged real email, privilege setup, actual WebAuthn devices and recovery rehearsal remain open. |
| SEC-04 / SEC-05 | Native access boundaries verified. Actual ingress and RDS roles and hosted multi-task controls remain open. |
| DB-01 / OPS-02 | Earlier lock-budget and compatibility rehearsal verified natively. Staging with real deployment pair, table cardinality, rollback and RTO/RPO still required. |
| DB-02 | Approved development and staging design accepted. Test-only prototype passed. Operational implementation/staging rehearsal, commercial legal/privacy/financial review and separately approved activation remain pending. No runtime changes. |
| BE-08 historical reconciliation | Existing historical pending cash rows require authorized read-only counts and separate decision before any correction. |
| QA / OPS-01 / OPS-03 | Full native tests and packaged local smoke passed. Exact candidate Linux Docker/Testcontainers, final container health/non-root read-only smoke, release workflows, staging and protected approval evidence remain outstanding. |
| Frontend accessibility/release | Responsive sampled checks pass. Physical mobile, full assistive technology, real staged asset availability and cache behavior remain open. |

Each score uses five criteria rated 0 (unverified/absent), 1 (partial) or 2 (adequately implemented and evidenced). They describe engineering quality and evidence available today.

| Area | Score | Criteria (each out of 2) |
| --- | ---: | --- |
| Architecture | 9/10 | Feature ownership 2, modular deployment 2, explicit recovery/transaction boundaries 2, dependency direction 1, workflow cohesion 2 |
| Backend | 9/10 | API/role guards 2, transactions 2, race/replay 2, persistence boundaries 2, residual orchestration complexity 1 |
| Frontend | 9/10 | Route/query ownership 2, error recovery 2, tests/contracts/build 2, accessibility breadth 1, bundle and render bounds 2 |
| SOLID and maintainability | 9/10 | Responsibility ownership 2, shared domain rules 2, readable changed modules 2, dependency clusters 1, architecture simplicity 2 |
| Database | 9/10 | Financial invariants/history 2, migration/restore evidence 2, least-privilege 2, concurrency 2, production policies/capacity 1 |
| Performance | 7/10 | Lock/query evidence 2, deterministic concurrency 2, transfer/render bounds 2, synthetic coverage 1, representative capacity 0 |
| Security | 7/10 | Authentication 2, isolation 2, privileged identity design 2, dependency/container assurance 1, hosted enforcement 0 |
| QA | 8/10 | Unit/controller 2, native PostgreSQL 2, frontend 2, actual Docker gate 0, browser/API/static/IaC evidence 2 |
| Deployment/recovery | 5/10 | Infrastructure/mock testing 2, release evidence rules 2, rollback planning 1, live staging 0, live restore 0 |

| Readiness level | Decision |
| --- | --- |
| Local engineering | Verified for implemented changes with the explicit Testcontainers/environment limitation and remaining security findings. Ready to submit for review. |
| CI | Awaiting approval to push and run the exact candidate on Linux. A green ordinary CI run must include real Testcontainers. Release-preflight scans remain blocked by unresolved HIGH findings in the frontend base. |
| Staging | Blocked until exact built images pass preflight, protected environments and staging prerequisites are available, and staging/rehearsal is separately authorized. |
| Commercial production | Blocked pending staged identity/ingress/scale, image and rollout evidence, real rollback/restore, policy reviews including DB-02, financial reconciliation and release authorization. |

## 8. Prepared pull request

Suggested review target `main`, using local `fix/tayyar-integrated` as the compare branch after owner-approved GitHub integration. The remote is still at the confirmed reference above. Preserve the atomic commits and earlier audit history. Review the full integration branch including its earlier remediation and retention prototype.

**Suggested title** — Tayyar audited release candidate hardening and verification

**Suggested description** — Complete the local engineering optimization and security verification following the approved retention design. Includes staff pagination and coherent reads, administrator MFA/recovery responsibility separation, route bundle savings, sanitized load-test evidence, NGINX maintenance and Maven build dependency security updates. Full local regression includes 69 backend unit/controller tests, 261 PostgreSQL integration methods, 153 frontend tests, two summary tests, real Chromium and packaged system smoke, Terraform validation and security scans. The candidate has an explicit Docker/Testcontainers environment limitation and outstanding HIGH frontend base-image findings. Runtime retention remains disabled and checkout replay authority is permanent.

Review checklist:

- [ ] Owner authorizes the GitHub push/PR operation and confirms base branch and review policy.
- [ ] Linux CI runs frontend and backend gates for the exact commit with Docker healthy and Testcontainers assertions passing.
- [ ] Build and scan exact image digests. Clear remaining HIGH/CRITICAL findings under the existing policy and demonstrate read-only, non-root runtime health. Review builder supply-chain findings and historical synthetic token scan disposition.
- [ ] Verify confidentiality of CI artifacts, protected environments, branch protection and release evidence requirements.
- [ ] Before any approved staging rollout, obtain operational mail/WebAuthn/ingress/RDS/scale evidence and complete compatibility, rollback and restore rehearsal.
- [ ] Commercial production retention review and separately approved enforcement remain mandatory. Preserve historical financial records and checkout replay authority.

**GitHub integration verdict** — the local branch and review materials are prepared. This report is evidence for a pull request review, with merge and release contingent on successful external gates and explicit authorization.
