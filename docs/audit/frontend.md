# Frontend audit

Reviewed revision 691c399. Findings below are verified by tracing current source unless marked as a risk or improvement. Browser and full-suite results are tracked in the main audit. Line references are against this revision. The [file coverage ledger](frontend-coverage.md) records the depth of inspection per file.

## Executive assessment

The React/Vite SPA serves four role-based workspaces. React Router gates navigation, a Query client owns server state, feature API adapters use same-origin HttpOnly-cookie sessions and CSRF headers, and the Spring API remains the authority for permissions, prices, and state transitions. Owner, driver, and admin workspaces load in separate chunks. Customer discovery and cart share the session boundary, which invalidates requests and removes server-state caches on an identity change. The checked relative-import graph reached all 87 production TypeScript/TSX runtime modules from main with 365 edges and zero module import cycles. The scanner covers static and literal dynamic relative imports and excludes type declarations, test modules, and stylesheet rules. It cannot establish that every export or code branch is used.

The purchase flow now previews an authoritative cash quote, preserves an uncertain submit in session storage, and verifies the same attempt after reload. Driver success has a different recovery gap, and admin support cannot complete the failed-delivery workflow through its browser route. Address editing can report failure after a committed profile write. Those are the most important frontend remediation targets. Actual responsive rendering, browser compatibility, contrast, screen reader behavior, and long-duration polling are qualified by the main audit’s runtime evidence.

## Findings

### FE-01 — Admin support cannot close a failed delivery from the application

- **Severity P1 | Confidence High | Verified operational UI gap | Admin order support**
- **Evidence and cause.** The order page renders an explicitly read-only snapshot. The Admin adapter has no failed-delivery command. The backend already exposes a restricted command that requires current order and assignment versions, a reason, and confirmation that no cash was collected. The Admin order contract omits the version the backend already includes in the assignment projection. [OrdersPages.tsx:16–21](../../frontend/src/admin/OrdersPages.tsx#L16-L21) · [admin.ts:21–23](../../frontend/src/api/admin.ts#L21-L23) · [contracts.ts:434](../../frontend/src/api/contracts.ts#L434) · [AdminDtos.java:48–52](../../backend/src/main/java/com/tayyar/admin/AdminDtos.java#L48-L52) · [AdminDeliveryAssignmentController.java:26–32](../../backend/src/main/java/com/tayyar/delivery/dispatch/AdminDeliveryAssignmentController.java#L26-L32) · [DeliveryRecoveryService.java:42–78](../../backend/src/main/java/com/tayyar/delivery/dispatch/DeliveryRecoveryService.java#L42-L78)
- **Impact.** A dispatcher cannot use the normal console to release an assigned driver or reconcile an uncollected cash payment after a failed attempt. Manual API operations become the fallback. The backend command exists, so this is a missing operator workflow rather than missing server recovery logic.
- **Solution and complexity M.** Add a versioned, role-scoped recovery action to the Admin detail, show cash eligibility and explicit confirmation, and refetch affected order, assignment, and driver views. Retain backend validation. Cover successful and idempotent recovery, cash eligibility, stale versions, permissions, and an ambiguous response in a browser or contract integration test.

### FE-02 — Address save can report failure after committing profile changes

- **Severity P2 | Confidence High | Verified logic defect | Customer addresses**
- **Evidence and cause.** One form action awaits a create or edit, then sends a separate versioned zone mutation. Only overall success refreshes the cached list and closes the form. Both controllers commit independently. An accepted profile write followed by rejected or lost zone write leaves the form presenting a generic error while the saved state has already changed. A pending create form retries create again, and a pending edit can submit its original optimistic version. [AddressesPage.tsx:40–41](../../frontend/src/pages/AddressesPage.tsx#L40-L41) · [AddressesPage.tsx:71–80](../../frontend/src/pages/AddressesPage.tsx#L71-L80) · [addresses.ts:6–10](../../frontend/src/api/addresses.ts#L6-L10) · [AddressController.java:33–51](../../backend/src/main/java/com/tayyar/address/AddressController.java#L33-L51) · [AddressController.java:71–76](../../backend/src/main/java/com/tayyar/address/AddressController.java#L71-L76)
- **Impact.** A new address can persist without its selected managed zone and be unusable at checkout. Repeated create can add duplicate addresses, and stale edit retries can fail again.
- **Solution and complexity M.** Prefer one backward-compatible transactional address write that validates the effective zone before commit. If the calls stay separate, persist the returned address ID/version, expose the partial outcome, refresh immediately, and retry only the pending zone step. Test failed second step on create and edit, lost response, and concurrent zone/version changes. Existing address test samples a make-default command. [AddressesPage.test.tsx:12](../../frontend/src/pages/AddressesPage.test.tsx#L12)

### FE-03 — Drivers cannot confirm a committed delivery after a lost response

- **Severity P2 | Confidence High | Verified recovery gap | Driver delivery and COD**
- **Evidence and cause.** The only completion receipt is the POST result, held in component state. On error the page refetches profile, active list, and active detail. Once the command commits, active detail filters the closed assignment out and sends 404. The resulting unavailable screen cannot identify delivery outcome or payment state. Existing tests separately mock a network error with active detail and a terminal/foreign 404. [DriverApp.tsx:173–209](../../frontend/src/driver/DriverApp.tsx#L173-L209) · [DriverApp.tsx:221–233](../../frontend/src/driver/DriverApp.tsx#L221-L233) · [DriverOperationsQuery.java:62–72](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsQuery.java#L62-L72) · [DriverOrderService.java:69–122](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOrderService.java#L69-L122) · [DriverApp.test.tsx:126–142](../../frontend/src/driver/DriverApp.test.tsx#L126-L142)
- **Impact.** A driver can finish the physical handoff and collect cash yet remain unable to confirm the server recorded payment. Generic unavailable is indistinguishable from reassignment or another terminal outcome from the driver's view.
- **Solution and complexity M.** Provide an ownership-checked, minimal completion receipt read or safe idempotent replay for the same assignment, avoiding disclosure of old customer address details. Test committed command with lost response, reload, one cash transition, and cross-driver restrictions.

### FE-04 — Mobile checkout announces an order submission before quote review

- **Severity P2 | Confidence High | Verified responsive source defect | Checkout**
- **Evidence and cause.** The shared submit handler only requests a quote when none has been reviewed. Desktop renders Review total in that state. The sticky mobile button uses fixed Place order · Cash text and an equivalent fixed accessible name on every state other than placing. CSS displays the fixed control at widths up to 560px. [CheckoutPage.tsx:154–162](../../frontend/src/pages/CheckoutPage.tsx#L154-L162) · [CheckoutPage.tsx:208–213](../../frontend/src/pages/CheckoutPage.tsx#L208-L213) · [checkout.css:92–103](../../frontend/src/pages/checkout.css#L92-L103)
- **Impact.** A mobile customer can mistake quote preview for a placed order, or avoid reviewing price because the action looks final. Server quote validation still protects the amount committed.
- **Solution and complexity S.** Use the same derived action label, accessible name, progress state, and quote confirmation for both controls, preferably rendering a single responsive primary action. Test 390px touch and keyboard paths with zero order requests at preview and exactly one on confirmed submit.

### FE-05 — Delivery failure is rendered as active and continues polling

- **Severity P2 | Confidence High | Verified contract drift | Customer order tracking**
- **Evidence and cause.** The Java enum calls DELIVERY_FAILED terminal. The frontend labels it but omits it from both the terminal set used by the 20-second polling predicate and the failed set used by status badge and timeline. The fallback icon represents an active wait and the ordinary timeline does not render the failed reason as its result. [OrderStatus.java:10–20](../../backend/src/main/java/com/tayyar/order/OrderStatus.java#L10-L20) · [orderStatus.ts:3–11](../../frontend/src/utils/orderStatus.ts#L3-L11) · [OrderStatus.tsx:5–20](../../frontend/src/components/OrderStatus.tsx#L5-L20) · [OrderDetailPage.tsx:24–32](../../frontend/src/pages/OrderDetailPage.tsx#L24-L32)
- **Impact.** Customers see a conflicting active-state affordance when no delivery is pending. Browser tabs repeatedly fetch terminal details.
- **Solution and complexity S.** Use one exhaustive frontend status metadata record for labels, tone, terminal state, progress, and refresh policy. Add parity tests for all API statuses and verify a live transition to DELIVERY_FAILED stops polling and renders terminal copy.

### FE-06 — Saved-address and anonymous discovery selectors silently omit later delivery zones

- **Severity P2 | Confidence High | Verified scale boundary | Discovery and addresses**
- **Evidence and cause.** The zone client fixes page=0 and size=100. Both surfaces read items without a pagination or search path, but the backend zones window can return additional pages and exposes total. This differs from saved-address listing, whose backend really caps the account at 100 rows. [discovery.ts:52–54](../../frontend/src/api/discovery.ts#L52-L54) · [HomePage.tsx:28–42](../../frontend/src/pages/HomePage.tsx#L28-L42) · [AddressesPage.tsx:53–65](../../frontend/src/pages/AddressesPage.tsx#L53-L65) · [AddressesPage.tsx:91](../../frontend/src/pages/AddressesPage.tsx#L91) · [DiscoveryQuery.java:345–370](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java#L345-L370) · [AddressService.java:66–69](../../backend/src/main/java/com/tayyar/address/AddressService.java#L66-L69)
- **Impact.** When activated zones exceed one page, some otherwise eligible customers cannot choose a valid zone from the ordinary UI. A previously saved later-page zone can lack a matching option.
- **Solution and complexity M.** Use server-paginated city/zone selection with search or progressive loading. Preserve a chosen ID via a selected record outside the current page. Test the first/last result, the 101st zone, inactive and existing saved choices, and load/error/empty states.

### FE-07 — A save toggle guesses membership from an incomplete Favorites page

- **Severity P3 | Confidence High | Verified bounded behavior | Discovery favorite controls**
- **Evidence and cause.** The button requests exactly the newest 100 rows, uses membership in that slice as saved status, and chooses the write from it. The backend list has no overall 100-row storage limit, and the PUT is intentionally idempotent. The documented first-page tradeoff saves list traffic but an older favorite can appear unsaved. Opening the paginated list uses different cache keys and no path merges those pages into the button query. Non-401 mutation errors are also invisible to users. [FavoriteButton.tsx:24–32](../../frontend/src/components/FavoriteButton.tsx#L24-L32) · [FavoriteButton.tsx:41–61](../../frontend/src/components/FavoriteButton.tsx#L41-L61) · [FavoritesPage.tsx:18–23](../../frontend/src/pages/FavoritesPage.tsx#L18-L23) · [FavoriteStore.java:15–37](../../backend/src/main/java/com/tayyar/favorite/FavoriteStore.java#L15-L37) · [frontend/README.md:55](../../frontend/README.md#L55)
- **Impact.** A customer with more than 100 visible saved restaurants sees a false unsaved heart and the first click attempts another save instead of the expected remove. Local cache metadata can increment even if the existing favorite row remains the same. Interrupted writes outside session errors supply no next action.
- **Solution and complexity M.** Return viewer-specific favorite state with the current page through a bounded membership query, then drive the toggle from confirmed state and surface failures. Cover the 101st saved restaurant, idempotent add, removal, cache consistency between pages, and server rejection.

### FE-08 — Removing the last row can strand a customer on an out-of-range page

- **Severity P3 | Confidence High | Verified logic defect | Favorites and unread notifications**
- **Evidence and cause.** Writes invalidate/refetch but retain the current page. The Pager is rendered only when total pages exceed one. An out-of-range empty response after a change from two pages to one hides Previous and renders the overall empty-state copy even if records remain on page zero. [FavoritesPage.tsx:24–47](../../frontend/src/pages/FavoritesPage.tsx#L24-L47) · [NotificationsPage.tsx:16–33](../../frontend/src/pages/NotificationsPage.tsx#L16-L33)
- **Impact.** Removing the only item on the second Favorites page or marking the only unread notification there as read can force users to reload or reset a filter to see remaining records.
- **Solution and complexity S.** Clamp page index to the latest available page after settled query responses, keeping recovery navigation available while correcting. Test a 13-to-12 favorites shrink, an 11-to-10 unread shrink, removal to zero, and a concurrent shrink.

### FE-09 — Account menu semantics and focus diverge from keyboard behavior

- **Severity P2 | Confidence High | Verified static accessibility gaps | Shared header and dialog controls**
- **Evidence and cause.** The account disclosure renders menu/menuitem roles on desktop and mobile. Opening retains focus on its button, and the implementation lacks the menu focus movement, Escape handling, and trigger restoration described for those roles. The generic ConfirmDialog and address editor set initial focus but provide no cleanup to restore it. The Admin ReasonDialog already implements restoration and is a useful local precedent. [AppHeader.tsx:24–48](../../frontend/src/components/AppHeader.tsx#L24-L48) · [AppHeader.tsx:64–68](../../frontend/src/components/AppHeader.tsx#L64-L68) · [ConfirmDialog.tsx:5–12](../../frontend/src/components/ConfirmDialog.tsx#L5-L12) · [AddressesPage.tsx:29–41](../../frontend/src/pages/AddressesPage.tsx#L29-L41) · [admin/shared.tsx:21–28](../../frontend/src/admin/shared.tsx#L21-L28) · [W3C menu-button pattern](https://www.w3.org/WAI/ARIA/apg/patterns/menu-button/) · [W3C modal-dialog pattern](https://www.w3.org/WAI/ARIA/apg/patterns/dialog-modal/)
- **Impact.** Keyboard and assistive-technology users encounter roles that promise unsupported interactions and can lose their location when cancelling a cart replacement, cart clear, or address dialog.
- **Solution and complexity S–M.** Use a disclosure with native links and coherent focus handling, or implement the full menu behavior. Reuse one dialog focus lifecycle for initial focus, trap, Escape, trigger restoration, and a logical fallback when the invoking element disappears. Test desktop/mobile keyboard order, activation, Escape, and focus after cancel and success. Include a real browser and screen reader check.

### FE-10 — Lazy route failures have loading coverage without a recovery boundary

- **Severity P2 | Confidence High for missing boundary, Medium for frequency | Static failure-path gap | Application shell**
- **Evidence and cause.** App uses Suspense for all three lazy workspaces but has no route-level or root render error boundary. main mounts the App directly. A rejected dynamic import is a render error, while Suspense covers the pending import. Production stale chunks, network failure, or an unexpected runtime contract can leave the workspace without its own recovery UI. [App.tsx:19–21](../../frontend/src/app/App.tsx#L19-L21) · [App.tsx:44–47](../../frontend/src/app/App.tsx#L44-L47) · [main.tsx:16–24](../../frontend/src/main.tsx#L16-L24) · [React lazy reference](https://react.dev/reference/react/lazy)
- **Impact.** An affected user can lose the whole shell or actionable next step at a workspace entry. Actual production chunk failure frequency is unknown.
- **Solution and complexity M.** Add root and role-workspace recovery boundaries with safe logging and retry/reload behavior appropriate to chunk integrity. Preserve uncertain checkout recovery. Test a rejected lazy import, a render failure inside a role route, and working sibling routes after recovery.

### FE-11 — Discovery fabricates an ETA maximum and advertises a no-op share action

- **Severity P3 | Confidence High | Verified presentation defects | Browse and restaurant detail**
- **Evidence and cause.** RestaurantCard adds ten minutes to the API minimum even though the service projection contains no maximum. The restaurant detail correctly uses a branch range when available. The restaurant hero also renders a named Share restaurant button without an event handler or form action. [RestaurantCard.tsx:29–31](../../frontend/src/components/RestaurantCard.tsx#L29-L31) · [DiscoveryDtos.java:68–76](../../backend/src/main/java/com/tayyar/discovery/DiscoveryDtos.java#L68-L76) · [DiscoveryQuery.java:135–137](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java#L135-L137) · [RestaurantPage.tsx:148–149](../../frontend/src/pages/RestaurantPage.tsx#L148-L149)
- **Impact.** Live cards show an unsupported upper estimate that can disagree with branch details. The share control creates a dead end for pointer and keyboard users.
- **Solution and complexity S.** Show a minimum as “from” or use the real branch range, and implement sharing with on-screen feedback or remove the control until supported. Test a branch with a wider ETA range and keyboard activation of the share affordance.

### FE-12 — Operations styles can affect pages beyond their route

- **Severity P3 | Confidence Medium | Static cross-route style risk | Frontend shared styles**
- **Evidence and cause.** The main stylesheet imports Owner operations CSS for every route. It styles unqualified table, th, td, and responsive table elements, while the Admin mobile rules also change table display. Global selectors lack an ownership boundary. Browser-computed cross-route effects remain unverified. [styles/index.css:9](../../frontend/src/styles/index.css#L9) · [operations.css:64,73](../../frontend/src/restaurant/operations.css#L64) · [admin.css:12,23](../../frontend/src/admin/admin.css#L12)
- **Impact.** Global CSS precedence can change table presentation, and future customer tables can inherit Owner assumptions. This is a style isolation risk rather than a confirmed after-navigation visual regression.
- **Solution and complexity S–M.** Scope tables to their explicit operations components, centralize the responsive table pattern where behavior is genuinely shared, and preserve table headers at narrow widths. Verify computed styles and accessibility after Owner-to-Admin navigation, fresh direct loading, and mobile zoom.

## Architecture, code quality, and performance

The role-based code split, feature API adapters, authoritative version checks, and query ownership are practical for this SPA. Menu management and the driver assignment form already use feature-local contracts and helpers. Comparable customer, driver, and admin code can be separated by responsibility when modified. A scan proves reachability and import topology, not production bundle tree-shaking or runtime coverage.

| Candidate | Lines and responsibilities | Decomposition worth considering |
| --- | --- | --- |
| [api/contracts.ts](../../frontend/src/api/contracts.ts) | 436 lines covering account, discovery, cart, checkout, orders, notifications, admin, and other DTOs | Move maintained contracts to feature adapters and make enum and money types authoritative. Use FE-01 and FE-05 to verify alignment at the wire boundary. |
| [driver/DriverApp.tsx](../../frontend/src/driver/DriverApp.tsx) | 264 lines covering role guard, shell, profile, assignment list, polling, detail, payout messaging, and transitions | Separate route/shell, queue, and delivery component and keep a single receipt-reconciliation workflow. |
| [pages/CheckoutPage.tsx](../../frontend/src/pages/CheckoutPage.tsx) | 214 lines covering form, quote identity, mutation error routing, session recovery, receipt navigation, and two responsive actions | Extract the workflow state and reusable summary/primary action around the existing pending-attempt helper. Test quote and receipt invariants as state transitions. |
| [pages/RestaurantPage.tsx](../../frontend/src/pages/RestaurantPage.tsx) | 190 lines, with a longest line of 1,908 characters. Covers discovery and review queries, branch selection, versioned menu pagination, cart mutations, and substantial markup | Separate restaurant facts, menu browsing, and cart action control. Keep the measured branch/menu consistency rules beside their query keys. |

No runtime import cycle appeared in the static graph. The audit did not infer dead exports from import reachability. Existing customer screens and both variable font families enter eagerly from App and main, while staff workspaces are lazy. Analyze artifact bytes with the main build results before changing split granularity. Shared favorites queries avoid one request per card. Customer and driver polling is scoped to screen lifecycles but FE-05 adds unnecessary terminal reads. Query request cancellation, browser first-paint/interaction measurements, and sustained hidden-tab/foreground transitions lack measured evidence in this review. [App.tsx:1–21](../../frontend/src/app/App.tsx#L1-L21) · [main.tsx:1–16](../../frontend/src/main.tsx#L1-L16)

## Integration and defensive browser-state review

| Journey | Statically traced handoff | Gaps tied to findings |
| --- | --- | --- |
| Customer discovery through checkout | Discovery and branch/menu pages feed a versioned, server-owned cart. Address/default selection determines the location filter. Checkout reviews a server quote before using the persisted attempt and transitions to the receipt route on confirmation. | FE-02, FE-04, FE-06, FE-11 |
| Customer after delivery | Order detail uses the API status/history and stops polling based on frontend terminal metadata. Notifications and favorites are paginated customer-scoped reads, and review operations are gated by delivered orders. | FE-05, FE-07, FE-08 |
| Restaurant owner and staff | Workspace role and selected restaurant/branch scope gate forms and queue operations. Hours and Menu use server versions and explicit stale-state handling, and the queue polls independently of row count in the visible page. | FE-10, FE-12 |
| Driver and admin | Admin reads and prechecks current order and driver data during assignment. Driver uses versioned pickup and completion with confirmation, then updates/refetches server cache. Admin support reads the retained assignment snapshot. | FE-01, FE-03, FE-10 |

The client includes credentials and requests CSRF metadata before writes. It checks a session generation before handing data back to adapter callers, reacts to HTTP 401 centrally, and remounts private views when identity or roles change. A sink/storage scan found no direct HTML rendering sinks in production TypeScript. The intentional browser storage writes hold an active checkout attempt or the selected restaurant identifier. The checkout attempt is keyed to the customer and validated before replay. Client role gates improve navigation and do not provide API authorization. Server permissions, dependency advisories, cookie deployment behavior, and cross-origin controls belong to the main security and backend audit. [client.ts:16–71](../../frontend/src/api/client.ts#L16-L71) · [sessionCache.ts:10–50](../../frontend/src/api/sessionCache.ts#L10-L50) · [SessionBoundary.tsx:6–12](../../frontend/src/app/SessionBoundary.tsx#L6-L12) · [checkoutAttempt.ts:16–37](../../frontend/src/pages/checkoutAttempt.ts#L16-L37) · [RestaurantContext.tsx:20–29](../../frontend/src/restaurant/RestaurantContext.tsx#L20-L29)

## Accessibility, localization, and test limits

The source includes responsive breakpoints, reduced-motion rules in checkout and driver areas, global focus-visible styling, accessible action names on many icons, query status roles, and explicit empty/error views. The current HTML document and copy are English. Currency/date rendering is spread across browser-default and en-EG formatters. Explicit timezone display in operational views and Arabic/RTL support would need product requirements and representative browser coverage. No specific RTL requirement was inferred from the EGP/Cairo sample data. Test UI widths, browser zoom, mobile safe areas, text contrast, touch interaction, and keyboard/screen-reader flows in the project’s supported browser matrix. [index.html:1–7](../../frontend/index.html#L1-L7) · [money.ts:1–5](../../frontend/src/utils/money.ts#L1-L5) · [admin/shared.tsx:9](../../frontend/src/admin/shared.tsx#L9) · [checkout.css:108–113](../../frontend/src/pages/checkout.css#L108) · [driver.css:139–141](../../frontend/src/driver/driver.css#L139)

The repository has 23 frontend test files and runs Vitest with jsdom. The sampled tests contain useful assertions for uncertain checkout recovery, versioned driver commands, capability checks, and stale admin writes. Several suites intentionally mock API adapters, so passing tests alone cannot establish real wire fidelity or CSS behavior. The main audit owns the exact execution record and evidence. Useful missing combinations include lost completion response after committed cash collection, partial address failure, real mobile quote action, a terminal update via polling, and paginated zones/favorites boundary cases. [vite.config.ts:5–12](../../frontend/vite.config.ts#L5-L12) · [CheckoutPage.test.tsx:97–143](../../frontend/src/pages/CheckoutPage.test.tsx#L97-L143) · [AdminApp.test.tsx:70–132](../../frontend/src/admin/AdminApp.test.tsx#L70-L132)

The older integration audit remains useful context for regressions, with several prior findings already addressed at this revision. Owner navigation now retains accessible labels, mobile Admin Sign out is visible in current CSS, Admin ReasonDialog returns focus, branch/delivery numeric values normalize before form validation, and assignment choices page on the server. Historical browser observations are not current-run evidence. [Prior integration audit](../final-full-system-integration-audit.md) · [RestaurantShell.tsx:25–26](../../frontend/src/restaurant/RestaurantShell.tsx#L25-L26) · [admin.css:22](../../frontend/src/admin/admin.css#L22) · [admin/shared.tsx:21–28](../../frontend/src/admin/shared.tsx#L21-L28) · [DeliveryPage.tsx:26–29](../../frontend/src/restaurant/DeliveryPage.tsx#L26-L29) · [DriverAssignmentForm.tsx:30–38](../../frontend/src/admin/drivers/DriverAssignmentForm.tsx#L30-L38)

## Remediation order

1. Complete admin recovery and driver receipt recovery around the existing authority and cash guards. Close address partial-save behavior and validate the small-screen quote interaction across UI and API.
2. Fix delivery-failed status parity, paginated zone availability, shared dialog/menu accessibility, and workspace failure recovery.
3. Correct favorites membership and page clamping, remove unsupported discovery promises, and reduce stylesheet and module coupling when touching those paths.

## Findings from the full-content follow-up

### FE-13 — Retrying a branch override can overwrite another editor's change

**P2 · High confidence · Source-verified concurrency defect · Restaurant menu overrides**

- **Evidence and root cause.** The override mutation posts both price and availability. On a version conflict it fetches the latest menu version, then attaches that version to the unchanged stale draft. It does not compare the fresh fields with the original base. The next normal submit makes both fields current again. [Override write and conflict handler](../../frontend/src/restaurant/menu/BranchOverrides.tsx#L39-L56) · [Effective override contract](../../frontend/src/restaurant/menu/contracts.ts)
- **Impact.** A user who intended to edit only the price can silently restore another owner's earlier availability value.
- **Solution and complexity.** Medium. Keep draft, base, and refreshed fields separate. Clearly show the conflict and submit only agreed changes with the refreshed version.
- **Required regression tests.** Use two editors. Change availability in one and price in the other. Confirm a stale retry does not restore the prior availability, and that a same-field conflict requires review.

### FE-14 — Branch operation and staff removal failures have no rendered feedback

**P2 · High confidence · Source-verified operator UX defect · Restaurant branches and staff**

- **Evidence and root cause.** Branch pause and activation mutations refresh on conflict but their errors do not reach the rendered feedback used by profile saves. Staff removal updates the view on success, but its dialog receives pending and confirm callbacks without an error display. The existing messages belong to other mutations. [Branch operations](../../frontend/src/restaurant/BranchesPages.tsx#L36-L48) · [Staff removal](../../frontend/src/restaurant/StaffPage.tsx#L23-L36) · [Dialog contract](../../frontend/src/components/ConfirmDialog.tsx)
- **Impact.** An operator may believe service or membership state changed after a failed request, or repeat it without knowing whether a retry is appropriate.
- **Solution and complexity.** Low. Render action-specific state and scoped errors, expose refreshed status on conflict, and preserve intended action context through retries.
- **Required regression tests.** Simulate network failure and version conflict on branch operation and staff removal. Assert visible, announced feedback, accurate persisted state, and successful recovery.

The frontend full-file ledger reconciles 133 non-empty tracked files plus one empty placeholder. The lockfile received dependency review. See [full-content progress](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/frontend-deep-progress.md).
