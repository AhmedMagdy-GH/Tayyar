# Tayyar MVP acceptance report

- **Baseline** `c61d22c73a907c4206f4de5d66d4dc49d52d3de3` on main
- **Tested application revisions** `2e3a6c3` for the complete browser matrix and `dd7b6bf` for the rebuilt queue fix and targeted acceptance rerun. Review [PR #3](https://github.com/AhmedMagdy-GH/Tayyar/pull/3).
- **Environment** Local Docker Engine 29.10.2, PostgreSQL 18.6, NGINX and the packaged frontend/backend, isolated in `tayyar-mvp-qa-c61d22c` at `127.0.0.1:18081`. All accounts and records were fictional. The QA application used the portfolio authentication profile.
- **Browser engines** Chrome 159, Edge 159 and Playwright Firefox 162.0.1. All ran headless.

## Acceptance verdict

**Local MVP acceptance is complete within the agreed scope.** The four original fixes and the newly reproduced active-queue filter defect passed targeted verification. No confirmed local release-blocking defect remains. The staging-only checks and limits of the local samples are recorded below.

## Coverage checklist

**Live** means a real browser interaction or an HTTP scenario against the running Docker application. **Regression** means evidence from the application’s frontend tests or the locally rerun PostgreSQL integration tests. **Route** means content, routing and viewport were checked after navigation. The levels describe how the evidence was collected. Read the outstanding column when a page supports more than the listed live interactions.

| Workspace and pages | Live and route results | Regression evidence and outstanding checks |
| --- | --- | --- |
| Public home, search, location, restaurant and menu | Home and restaurant rendered. Exact search with zero results, clear search, navigation and catalogue network retry passed. Owner pause/resume appeared in the public branch menu. The real menu add, increase, decrease and remove controls passed on the candidate. | Discovery and menu pagination, category reload, more areas, and branch/version changes have component and PostgreSQL coverage. The seeded delivery area sent the selected zone and returned the expected catalogue. Live HTTP verified public catalogue and review page boundaries. Large catalogue and area pagination use existing component evidence. |
| Login, registration, protected routes and fallbacks | Signed in, showed/hid the password, signed out, and was redirected from a protected route. Blank registration was rejected and a valid synthetic account was created. Unknown route returned home. The authenticated controls matched the customer role. | Identity suite covers session configuration and authentication failures. Administrator passkey ceremonies and real delivery of invitation mail were skipped in the portfolio profile. |
| Customer account and addresses | Account opened. Address form blocked invalid required inputs, closed with Escape and restored focus. Create, edit, default selection and confirmed delete passed. A JDBC session advanced past its expiry was rejected, and the browser returned to sign-in. | Real PostgreSQL cases cover address ownership and version conflicts. A separate loopback replica with a six-second absolute lifetime and 30-minute idle timeout rejected the session after 6.5 seconds despite successful activity at three seconds. |
| Cart, checkout and confirmation | Empty state and cart controls passed. Checkout required an authoritative quote, reused the same receipt after duplicate submission, and rejected a consumed cart. The browser recovered after the first committed response was interrupted. The live cart replacement prompt kept the original cart when declined. The promotional checkout ended at 132.50 EGP (125.00 subtotal plus 20.00 delivery with a 12.50 discount). Direct confirmation focused its heading after loading on the candidate. | Tests cover stale price, branch replacement, promotion cases, different replay keys, and checkout races. Additional quote, promotion and cart conflict combinations are covered by the existing tests. |
| Customer orders, notifications, favorites and reviews | Order list, detail and confirmation rendered. Customer cancellation closed the order and voided uncollected cash. Unread filter, mark one, mark all and empty unread state worked. Favorite and review creation passed in the HTTP smoke. Favorite removal and restoration, the order status filter empty state, review editing and stale-review recovery passed in Chrome. The live moderation endpoint rejected the customer, hid the review from public results while preserving customer history, then restored the same review. | Frontend tests cover per-page pagination, network outcomes, ownership and optimistic/cache behavior. Live HTTP verified distinct filtered customer order pages and distinct public review pages, each with an empty out-of-range page. Browser pagination boundary behavior retains component evidence. |
| Customer restaurant application and admin application list/details | Application created in the browser. Administrator opened the pending application and submitted approval. Approved detail history rendered with a wrapped narrow Firefox header. A fresh sign-in confirmed owner access. The old session had been invalidated after the role grant. | Component and PostgreSQL tests cover versioned decision conflicts, rejection, and approval history. Live browser rejection required a reason and granted no role. The live API allowed only the applicant to resubmit, returned 409 for a stale version and advanced the application to revision 21. Submission and decision pagers each navigated forward and back in the admin browser. Resubmission is an API capability. |
| Restaurant owner overview, branches, hours, menu, delivery zones and settings | All owner pages opened with authorized data. Pausing and resuming a branch propagated to the public menu. Live profile update and validation, branch creation/edit and active/inactive transitions, weekly hour changes, category/item creation with invalid inputs, item edit, branch price override/reset, category reorder and reload, and delivery fee validation/save passed. | Component and PostgreSQL suites exercise branch edits, schedules, menu creation/edit/reorder/overrides, delivery rules and scoped validation. The owner profile rejected a 2,001-character description and refreshed the authoritative description after a live stale write returned 409. Other editor-specific bounds retain automated evidence. |
| Restaurant staff page and invitation entry | Verified branch-scoped staff logged in. Owner-only staff, menu, settings, delivery, hours and branch routes returned the staff queue. Owner invitation validation, branch selection, simulated send, resend and revoke passed. Branch assignment/unassignment changed staff access, and removing membership revoked the staff session or permission. The fixture was restored for the final matrix. The staff invitation entry page rendered. | Local QA staff was provisioned directly as a fixture. Token acceptance and cross-branch access have PostgreSQL coverage. The live queue returned 404 when assigned staff selected a different branch by API. Real email delivery and link completion are on the staging checklist. |
| Owner/staff order queue and detail | Owner acceptance, preparation and pickup readiness passed via HTTP. The assigned staff member accepted the promotional order, started preparation and marked it ready through browser controls. A duplicate stale owner transition returned 409. The assigned staff view could reject a recovered order and the customer then saw REJECTED with VOIDED cash. | PostgreSQL and frontend tests exercise branch denial, queue polling, filters, allowed transitions and stale-response recovery. Both roles passed all four supported active statuses with the assigned branch, manual refresh and expected empty results. Staff could not select the unassigned branch. The backend pagination and populated combinations retain PostgreSQL evidence. |
| Driver dashboard, delivery list and detail | Driver changed availability in the browser. Assignment, pickup, delivery, completion receipt and the return to available state were verified with customer/admin cross-checks. The driver confirmed pickup, declined the first delivery confirmation, then confirmed cash collection and completed the promotional order in the browser. | Full driver tests cover stale versions, unavailable assignments, conflicting actions and reconciliation. The delivery-list route uses the single-active-assignment dashboard and exposes no paging control. A live interrupted assignment read showed the error and recovered on retry. Interrupted completion and stale pickup retain existing automated evidence. Administrator-driven failed-delivery recovery passed. |
| Admin overview, user list/detail, restaurant list/detail | All opened with scoped synthetic data. Exact email/role/status search, next/previous over 20 rows, and canceling the reason dialog passed. The reason validation, suspension and reactivation controls passed. Suspension revoked the existing session, and reactivation allowed a new sign-in. | The regression suites cover restaurant suspension/reactivation, user recovery and scope. Restaurant suspension and reactivation passed. Other status and action variants retain the acceptance suite evidence. The follow-up used synthetic suspensions and reactivations to exercise multi-page audit history. |
| Admin order list/detail, drivers and audit log | Routes opened. Payment amount and collectibility agreed with delivered and voided receipts. Driver assignment passed in both the live API and the administrator browser form. The promotional order showed 132.50 EGP paid and zero collectible in customer and administrator views. Driver provisioning succeeded for an eligible synthetic account after invalid ID validation. The admin failed-delivery dialog required explicit no-cash confirmation, then the order became DELIVERY_FAILED, cash became VOIDED and the driver became AVAILABLE. | Regression covers UI provisioning, versioned assignment, order filters, failure actions and audit pagination. The audit action and target filters passed. Both page controls were disabled on the original single-page fixture. The follow-up verified forward/back audit paging with more than 20 events and combined action, target type, target ID and actor filters. The order form rejected an invalid ID, then showed cancelled orders with VOIDED cash and zero collectible when corrected. |
| Administrator auth | Anonymous entry redirected to login. The portfolio admin returned to public discovery because this profile uses local/demo authentication. | Production-like WebAuthn challenge, origin, credential and recovery checks are covered by the automated suites. Physical passkeys, real email delivery and HTTPS environment verification are on the staging checklist. |

The route matrix includes anonymous access, fallbacks, customer pages, all owner routes, staff permissions, driver routes, administrator list/detail pages and the administrator authentication entry. No scenario in the outstanding column is counted as a live pass.

## Defects confirmed and fixed

| Commit | Reproduction and fix | Verification |
| --- | --- | --- |
| `ee0e317` | Chrome hit testing showed the artwork spark intercepted the pointer at the center of Add to Cart. Made menu image artwork pointer-transparent. | Docker browser regression clicks add, increment, decrement and remove. |
| `dc46927` | A signed-in operations-only administrator opened public discovery and the menu. The frontend offered customer cart controls and made forbidden customer reads and a cart write. Restricted customer actions and reads to the customer role while retaining public browsing and sign-out. | A real admin could browse through the same path without customer API denials. The restaurant component test covers disabled cart/address reads and hidden customer controls. |
| `437ae69` | Opened a receipt directly with the order response delayed. Focus stayed on the document body after the confirmation loaded. Focus now moves to the heading once the successful receipt is rendered. | Chromium reproduced the delay and verified focus on the heading. The confirmation regression checks focus after async detail load. |
| `2e3a6c3` | The admin application detail’s content was 445 px wide in Firefox at both 320 and 390 px. Its description inherited the action-row flex rule. Moved the flex rule to an explicit action class and allowed long descriptions to wrap. | Firefox measured document widths of 320 and 390 px with no out-of-viewport content. The hosted-compatible browser regression checks the description layout and overflow. |
| `dd7b6bf` | The owner/staff queue offered REJECTED, CANCELLED and DELIVERED even though the active queue rejects terminal statuses. Selecting REJECTED returned HTTP 400 in the browser. The filter now offers only the four supported active statuses and an all-active option. | The regression checks the available options. Owner and staff each tested all four status requests and manual refresh against the rebuilt application. |

Expected responses included 401 for an unsigned or expired session, 403 for disallowed direct API operations, 404 for a completed delivery’s active-detail lookup before receipt fallback, 409 for stale/duplicate business operations, and 429 when successive login cohorts exceeded the rate limit. Rate counters were cleared between deliberately separate test cohorts in the QA database only. No limit or runtime security policy was weakened.

## Scenario disposition

| Status | Result |
| --- | --- |
| Passed | All automated suites listed below, the complete candidate route matrix and the named live journeys in the checklist. |
| Failed and fixed | Five reproduced product defects across both passes. The final candidate passed their targeted regressions. The frontend timing findings were test setup issues. |
| Skipped | Physical administrator passkey and real invitation email in the portfolio profile. Staging, deployment and public-capacity testing were outside scope. |
| Unverified | Full assistive-technology and real-device coverage. The checklist identifies combinations verified through existing automated tests and the local sample limits. |

## Browser and responsive verification

- Baseline matrix used 52 route and role scenarios × five viewport widths × three browsers, for 780 navigations. Chrome and Edge each passed 260 of 260 route/geometry checks. Firefox passed 258 of 260, with both failures on the same admin page. The action checks independently found the defects documented above.
- Widths included 320, 390, 768, 1024 and 1440 CSS pixels. The matrix checked route destinations, expected rendered content, document overflow, visible control names, link fragments and browser errors. No uncaught page exceptions or console warnings were observed in the baseline navigation matrix. The 401 and 404 requests were expected. The 403 requests from public browsing were fixed.
- The complete candidate matrix passed **780 of 780** route and viewport checks, 260 in each browser. It logged no uncaught page exceptions, unexpected HTTP failures or overflow. The expected API responses were 105 unsigned-session HTTP 401 responses and 15 active-delivery HTTP 404 responses before the receipt fallback. Browser console errors matched those responses. A separate targeted run also passed all 90 checks across the six affected route and role cases.
- Keyboard verification covered sign-in, opening the account menu, Escape restoring the trigger focus, address-modal Escape, preserving access to sign-out, and focus after delayed order confirmation. Native Chromium zoom at 200% and 400% reflowed discovery, order confirmation and the administrator application detail from a 1280 px baseline to 640 px and 320 px without document overflow. Chromium forced-color mode confirmed the administrator dialog accessible name, forward and reverse focus wrapping, Escape and restored trigger focus. Real-device touch, a physical screen-reader pass and a full WCAG conformance review remain outside this sample.

## Final automated results

| Check | Result |
| --- | --- |
| Backend `mvn verify` with Docker Testcontainers | 69 unit/controller and 261 PostgreSQL integration tests passed with zero failures, errors or skips. Backend source was identical on the candidate. |
| Frontend builder | 154 tests in 25 files, lint, TypeScript and production build passed with the standard test command and no worker cap. A three-run repeat passed after stabilizing test setup, and the rebuilt queue candidate passed another standard run. See timing findings below. |
| Summary exporter | 2 tests passed, zero failures or skips. |
| Local Docker HTTP and browser workflow | 41 of 41 HTTP assertions passed again after rebuilding. All four authenticated portfolio browser workspaces passed, with the new real menu pointer regression. Eight Mermaid diagrams, five screenshot decodes and 122 relative links passed. |
| PostgreSQL and demo restart | Started the same three isolated containers after the engine had stopped. A previously saved review remained usable. PostgreSQL reported 25 successful migrations. Repeating the existing seed reported the fixture already present and preserved counts for users (28), orders (6), payments (6), reviews (2), and the paid (3) and voided (3) payment breakdown. |
| Repository regression baseline | Merged main’s application CI and hosted portfolio demo were green. See [application CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50982950094) and [portfolio verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50982950158). See [PR #3 checks](https://github.com/AhmedMagdy-GH/Tayyar/pull/3/checks) for Actions results on the published head. |

## Measurements

Safe mixed read workload, 400 HTTP requests over 25.29 seconds with at most eight concurrent requests (15.82 requests/s), no unexpected responses. Fifty samples per endpoint.

| Endpoint | p50 ms | p95 ms | Max ms |
| --- | ---: | ---: | ---: |
| Health | 3.87 | 5.42 | 21.87 |
| Restaurant discovery | 5.60 | 8.29 | 23.91 |
| Branch listing | 5.68 | 8.78 | 22.93 |
| Menu | 5.90 | 9.47 | 24.70 |
| Customer orders | 8.81 | 15.49 | 30.47 |
| Staff order queue | 8.98 | 15.43 | 31.30 |
| Driver profile | 7.69 | 14.21 | 30.77 |
| Administrator orders | 8.86 | 15.29 | 30.29 |

The performance run describes one developer host, a local loopback gateway, an isolated synthetic catalogue and the elapsed HTTP response time including body consumption. Results do not represent service-level targets or production capacity.

## Environment and operational limits

- The running QA stack used the existing Compose layout with a new project, image tags and PostgreSQL volume. At the end of testing, only the QA application services were stopped and the named QA PostgreSQL volume was confirmed present. Existing Docker projects and data were left intact.
- Payment is cash only for this MVP. Real production ingress, staging browser compatibility, paid infrastructure, public load capacity, and operational deployment were outside this acceptance run.
- Live follow-up used a bounded synthetic dataset and reused passing automated evidence for high-cardinality editor, menu and paging combinations. The 780 navigation result belongs to the original candidate. The queue change subsequently passed targeted owner/staff requests and the standard frontend suite.

## Frontend timing findings

- On the original local Docker builder with Node 24.24.0, pnpm 12.29.0 and 20 reported logical processors, the unmodified CI command reproduced two failures. The administrator role test was still waiting for its overview queries, and the restaurant role test was still in the lazy-workspace fallback when Testing Library's wait elapsed.
- After synchronizing the two workspace setups, two complete runs passed. A third loaded run exposed the same initial-render timing pattern in the Favorites and Home first-query assertions. The separate test-only commits synchronize those initial renders. The original assertions, runtime behavior, test defaults and workflow configuration are unchanged.
- Three full default runs after both test commits each passed 154 tests in 25 files. Lint and production build passed. The full default run with the queue fix also passed 154 tests. Hosted Ubuntu runs are recorded on the pull request.

## Staging verification checklist

- [ ] Enroll, challenge and recover with a physical administrator passkey over the intended HTTPS origin. Exercise the authorized recovery and lost-key procedures.
- [ ] Verify real staff invitation delivery, link acceptance, resend, expiry and revocation with the configured mail sender and representative email clients.
- [ ] Verify the deployed environment's DNS and TLS, runtime identity, secret injection, private PostgreSQL connectivity, migration evidence, health and monitoring, and backup restore and rollback procedures using the same immutable candidate.
- [ ] Run authorized representative staging load tests, including realistic order and driver traffic, database pool saturation and latency measurements against agreed service objectives. The local 400-request result remains a synthetic baseline.
- [ ] Complete the real-device touch and screen-reader walkthroughs on the staging workspace. The local zoom and forced-color checks cover the named browser scenarios.

Release preflight exercises application CI, mocked and validated infrastructure and image/runtime checks. The staging checklist records limits of the historical acceptance run. The current portfolio scope is the local Docker demo.
