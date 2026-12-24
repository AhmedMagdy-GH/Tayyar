# Documentation audit

Reviewed at `691c39985d4a8aad597256092204764ac794e04a`. The scope is the 26 tracked paths under `docs/` excluding the full-system smoke script. Every scoped path was inventoried. Every Markdown heading was screened. The file table records the exact sections read in addition to that heading pass. The dated run reports preserve evidence for their original snapshots.

## Findings

### DOC-01 · P2 · Checkout integration instructions omit required quote confirmation

**Confidence:** High. Verified documentation defect.  
**Application and module:** Web and API integration, checkout and promotions.  
**Evidence:** The frontend integration guide lists the checkout request and supplies a JSON example without `quoteVersion`. The same guide and the promotion checkpoint say customer promotion preview is unavailable. The current checkout guide correctly introduces quote confirmation in its API section, then describes a zero discount and the original pre-promotion lock sequence later in the same file. At the reviewed revision, the service checks the customer's quote version before creating a new purchase and evaluates a supplied promotion when calculating the quote. [Frontend contract, lines 7–24 and 45–54](../frontend-phase-3-contracts.md#checkout), [promotion checkpoint, lines 5–9](../module-15-promotions.md#v1-scope), [checkout guide, lines 8–29 and 128–150](../checkout.md#api-contract), [checkout service, lines 105–109 and 218–225](../../backend/src/main/java/com/tayyar/checkout/CheckoutService.java#L105-L109).

**Root cause:** The quote feature updated the main checkout guide's introductory section while the previous integration example and rules stayed in circulation.  
**Business and technical impact:** An API client built from the older example receives HTTP 409 `QUOTE_CONFIRMATION_REQUIRED` on final checkout. The pricing text can lead an integrator to display the wrong purchase terms when a promotion applies.  
**Recommended solution:** Maintain one current checkout contract covering quote, confirmation, promotion evaluation and successful receipt replay. Link to it from earlier phase notes. Document the distinction between a quote and a promotion redemption, the selections the quote binds, and the rate-limit caveat tracked in [BE-03](backend.md).  
**Implementation complexity:** Low, documentation only.  
**Required regression checks:** Exercise the documented request sequence with CASH, an applicable promotion, current and missing quote versions, and an unchanged successful retry. Assert the response codes and field names match the examples.

### DOC-02 · P3 · The deployment checklist expects an obsolete migration version

**Confidence:** High. Verified documentation defect.  
**Application and module:** Backend release verification, Docker and Flyway.  
**Evidence:** The deployment runbook says the rollout migration job completes V1–V15 and repeats that range beside its schema history verification query. The reviewed release source commits migrations through V19. The README requires applying all committed migrations. [Deployment runbook, lines 137–141 and 191–197](https://github.com/AhmedMagdy-GH/Tayyar/blob/691c39985d4a8aad597256092204764ac794e04a/docs/docker-deployment-readiness.md#credentials-bootstrap-and-migrations), [V19 source](../../backend/src/main/resources/db/migration/V19__record_checkout_quote_confirmation.sql), [README, lines 156–195](https://github.com/AhmedMagdy-GH/Tayyar/blob/691c39985d4a8aad597256092204764ac794e04a/README.md#schema-management).

**Root cause:** A checkpoint-specific migration count was left in steps written as the current deployment procedure.  
**Business and technical impact:** An operator following the manual check can misclassify the V19 schema or accept a V15 schema before launching a V19-era build. The Compose migration job applies committed scripts independently of this wording.  
**Recommended solution:** Compare successful Flyway history against the versioned migrations packaged by the release artifact. Keep the original V15 result under the historical verification heading.  
**Implementation complexity:** Low, runbook and verification instructions.  
**Required regression checks:** For an isolated release candidate, compare the packaged versions with successful schema history after an empty install and an upgrade from the previous release. Confirm a missing migration blocks the release check.

### DOC-03 · P3 · Earlier state tables omit active failed-delivery outcomes

**Confidence:** High. Verified documentation defect.  
**Application and module:** Backend and operator integration, dispatch, order, payment and notification.  
**Evidence:** The Admin checkpoint defers failed-delivery recovery. The driver lifecycle introduction describes `ACTIVE → COMPLETED` as the sole path, while its later operations section describes the admin failure route. The order/payment checkpoint tables and notification catalog omit the V17 `DELIVERY_FAILED` order, `FAILED` assignment and `VOIDED` cash payment and the V18 customer notification. [Admin checkpoint, lines 49–52](../module-17-platform-admin-operations.md#account-policy-and-concurrency), [driver operations, lines 11–17 and 129–139](../driver-operations.md#security-and-deferred-workflows), [order and payment checkpoint, lines 39–89](../order-payment-foundation.md#state-machines-and-audit), [notification checkpoint, lines 15–26](../module-16-notifications.md#persistence-model), [V17 source](../../backend/src/main/resources/db/migration/V17__support_failed_delivery_outcomes.sql), [V18 source](../../backend/src/main/resources/db/migration/V18__notify_failed_delivery.sql).

**Root cause:** The recovery feature updated the later dispatch guidance while milestone-era state tables and other module summaries kept describing their original rollout.  
**Business and technical impact:** Operators can miss the available recovery procedure for assigned orders. Consumers using those tables can omit labels or handling of failed-delivery statuses. The current recovery command is scoped to active assignments and explicit acknowledgement that no cash was collected. See [BE-01](backend.md) for the pre-assignment gap.  
**Recommended solution:** Link prior milestone tables to one current state and API reference with the failure command, its scope, and all resulting state transitions. Label older workflow summaries by release.  
**Implementation complexity:** Low, documentation only.  
**Required regression checks:** Verify the documented admin command's request and response against the existing assigned-order failure integration test. Check that the final states and notification type match the current API enum and V17–V18 migrations.

## File coverage

Line ranges are one-based and inclusive. “Screened” means the listed portions were read and the other sections were reviewed by headings. Generated verification outputs and historic logs retain the provenance limits of their original reports.

| Tracked path | Depth | Current relevance |
| --- | --- | --- |
| `docs/.gitkeep` | Zero-byte inventory | Directory marker. |
| [docs/addresses.md](../addresses.md) | Screened 29–66, 203–235 | Retention and default-address rules. Future-tense snapshot and zone integration claims describe the original module. Checkout now copies address details, and addresses support zone selection. |
| [docs/branches.md](../branches.md) | Screened 5–38, 72–104, 205–241 | Schedule, versioned management and assignment contracts. OWNER-only statements and the deferred downstream scope predate V16 restaurant staff and later modules. |
| [docs/cart.md](../cart.md) | Screened 8–40, 175–192 | Single active cart, replacement and retention. The wording around a future `CHECKED_OUT` cart, address selection and explicit price reconfirmation predates checkout. |
| [docs/checkout.md](../checkout.md) | Screened 1–186, 202–209, 231–249 | Mixed current and original V10 content. Quote confirmation is current. Receipt identity, the zero-discount claim, the lock map and remaining-work wording need revision. See DOC-01 and BE-03. |
| [docs/database-inspection.sql](../database-inspection.sql) | Full static read, 1–37 | PostgreSQL privilege and ownership inspection in a read-only transaction. The script was inspected as text. |
| [docs/delivery-zones.md](../delivery-zones.md) | Screened 80–142, 259–308 | Operations and serviceability contracts. The separate area-coverage check omits opening hours by design. Checkout has since implemented the minimum and opening checks described as future here. |
| [docs/discovery.md](../discovery.md) | Screened 8–39, 178–193 | Public API, bounded pagination and deferred scope. Current Web, cart and checkout integrations postdate this checkpoint. |
| [docs/docker-deployment-readiness.md](../docker-deployment-readiness.md) | Screened 123–142, 177–206 | Release gate and sample verification contain a stale migration range. See DOC-02. |
| [docs/driver-operations.md](../driver-operations.md) | Screened 9–40, 120–139 | Original V11 lifecycle and current admin failed-delivery procedure coexist. See DOC-03. |
| [docs/final-full-system-integration-audit.md](../final-full-system-integration-audit.md) | Screened historical sections 1–2, 12–16 and 27–29 | September 21–22 snapshot. V16 Compose result and read-only Admin order support describe that run. |
| [docs/final-system-audit.md](../final-system-audit.md) | Screened historical sections 1–3, 11–13 and 22 | September 12 V15 snapshot. Checkout identity, state oversight, tests and Docker data describe that revision. |
| [docs/foundation.md](../foundation.md) | Screened 32–55, 144–156 | Error envelope and early operational prerequisites. Identity-specific error responses and Compose orchestration arrived later. |
| [docs/frontend-phase-3-contracts.md](../frontend-phase-3-contracts.md) | Full read, 1–80 | Checkout example and promotion-preview claim are stale. See DOC-01. |
| [docs/identity.md](../identity.md) | Screened 55–81, 203–218 | Core session and CSRF instructions still describe the identity flow. Legacy scope statements predate privileged operational routes. Email delivery and recovery remain separate. |
| [docs/menu.md](../menu.md) | Screened 68–95, 209–226 | Versioned adjacent item move is documented. Future-tense consumer discovery and order snapshot claims date to the initial menu module. |
| [docs/module-15-promotions.md](../module-15-promotions.md) | Full read, 1–45 | Final redemption is transactional. The preview claim predates the quote endpoint. See DOC-01. |
| [docs/module-16-notifications.md](../module-16-notifications.md) | Full read, 1–92 | The original notification event catalog predates the V18 failed-delivery event. See DOC-03. |
| [docs/module-17-platform-admin-operations.md](../module-17-platform-admin-operations.md) | Full read, 1–65 | The recovery deferral has been superseded for assigned orders with no cash collected. See DOC-03. |
| [docs/module-21-local-load-baseline.md](../module-21-local-load-baseline.md) | Screened 1–8, 32–42, 136–151, 202–221 | Dated local evidence. Records the successful-replay rate-limit caveat cited in BE-03. |
| [docs/module-22-evidence-driven-performance.md](../module-22-evidence-driven-performance.md) | Screened 1–24, 130–160, 189–205 | Dated shared-host evidence on discovery and promotion locks. The capacity results apply to the original workload. |
| [docs/order-operations.md](../order-operations.md) | Screened 1–112, 157–173 | Customer and restaurant transaction boundaries. Remaining-work note predates driver completion, notifications and assigned-order recovery. |
| [docs/order-payment-foundation.md](../order-payment-foundation.md) | Screened 1–116, 163–173 | Original state tables and SQL constraints predate failed delivery, cash voiding and the current promotion discount constraint. See DOC-03. |
| [docs/production-hardening.md](../production-hardening.md) | Screened 60–82, 104–127 | Checkout limiter and ingress/security constraints. Docker and Web exclusions describe the historical checkpoint. |
| [docs/restaurants.md](../restaurants.md) | Screened 12–34, 169–182, 188–206 | Approval transaction and ownership. The consumer-eligibility and notification statements predate those features. |
| [docs/reviews-favorites.md](../reviews-favorites.md) | Full read, 1–36 | Ownership/moderation and favorite behavior. See [BE-04](backend.md) for concurrent read consistency. |

The local link scan covered standard inline Markdown links and looked for reference definitions in the 24 tracked Markdown files. It found three external inline links and zero local inline links or reference definitions. Historical filenames in code spans are provenance references. Their external or generated artifacts were outside link validation.
