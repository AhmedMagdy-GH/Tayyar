# Database, infrastructure and performance

All 19 application migrations were read in full. Current PostgreSQL evidence covers an empty V19 install, a populated V16-to-V19 upgrade, runtime permissions, 12 representative query plans and normal checkout and dispatch states. See [verification](verification.md).

Composite keys constrain branch, menu, order, and review records to the correct tenant. Partial uniqueness prevents duplicate active carts and assignments. Receipt uniqueness and immutability buttress checkout idempotency. Domain transition rules exist in Java and in database guards. Keep both under shared transition tests, and preserve the single local transaction for checkout and fulfillment. [Cart constraints](../../backend/src/main/resources/db/migration/V8__create_customer_carts.sql#L1-L29) · [Payment and order constraints](../../backend/src/main/resources/db/migration/V9__create_orders_and_payments.sql#L1-L98) · [Receipt context](../../backend/src/main/resources/db/migration/V10__create_checkout_receipts.sql#L1-L30) · [Assignment uniqueness](../../backend/src/main/resources/db/migration/V11__create_driver_delivery_operations.sql#L9-L28)

### DB-01 · P2 · Status constraint upgrades can block live traffic

**High confidence in DDL. Deployment-scale risk in Flyway.** V17 drops and immediately adds CHECK constraints on six order, payment, assignment and history tables. V18 repeats this for notifications. PostgreSQL usually validates the entire table and takes ACCESS EXCLUSIVE for those ADD operations. The small local fixture established compatibility, with duration under large-table concurrent load unmeasured. [V17](../../backend/src/main/resources/db/migration/V17__support_failed_delivery_outcomes.sql#L1-L19) · [V18](../../backend/src/main/resources/db/migration/V18__notify_failed_delivery.sql#L1-L5) · [PostgreSQL ALTER TABLE](https://www.postgresql.org/docs/18/sql-altertable.html)

- **Impact and root cause.** The release can block reads and writes behind the DDL, and long transactions can stall the migration. Existing validations are done while acquiring high-impact table locks.
- **Solution and complexity.** Medium. Set an explicit lock budget and first-release plan. For future changes, use staged compatible constraints and deferred validation where appropriate.
- **Regression evidence needed.** Run on forecast table sizes with concurrent readers and writers and record wait duration, write errors and safe abort behavior.

### DB-02 · P2 · Persistent data lifecycle is unspecified

**High confidence in source. Retention and capacity risk across orders, carts and notifications.** Order address snapshots retain street, building and optional location data behind immutable guards. Notifications have a delete guard and checkout receipts and consumed carts are retained. The repository specifies cleanup of temporary auth buckets, while the deployment guide leaves broader operations policy open. [Address snapshots](../../backend/src/main/resources/db/migration/V9__create_orders_and_payments.sql#L43-L63) · [Immutability](../../backend/src/main/resources/db/migration/V9__create_orders_and_payments.sql#L156-L165) · [Receipt and cart guards](../../backend/src/main/resources/db/migration/V10__create_checkout_receipts.sql#L14-L50) · [Notifications](../../backend/src/main/resources/db/migration/V14__create_notifications.sql#L26-L48) · [Auth cleanup](../../backend/src/main/java/com/tayyar/auth/AuthRateLimiter.java#L47-L53)

- **Impact and root cause.** Storage, restore size and personal-data lifecycle grow with use. History protection does not provide an authorized archive or redaction route.
- **Solution and complexity.** High. Decide retention by data class with product and operations, then separate immutable accounting facts from identifiers that can expire or be redacted.
- **Regression evidence needed.** Prove restoration, authorized lifecycle processing, preserved historical totals and correct active workflows on retained data.

### DB-03 · P2 · Promotion amount CHECK leaves a NULL case open

**High confidence in the invariant. Verified source defect in promotion schema.** The type check compares nullable amount fields without requiring the selected amount to be non-NULL. When the selected amount is absent and the other amount is NULL, the CHECK can evaluate to UNKNOWN, which PostgreSQL accepts. Normal writes validate the amount in Java. [Promotion constraint](../../backend/src/main/resources/db/migration/V13__create_promotions.sql#L7-L30) · [Validation](../../backend/src/main/java/com/tayyar/promotion/PromotionRules.java) · [PostgreSQL CHECK](https://www.postgresql.org/docs/18/ddl-constraints.html)

- **Impact and root cause.** An import, repair or future alternate writer can persist a promotion missing the value its pricing contract requires. Protection is incomplete at the database boundary.
- **Solution and complexity.** Low to medium. Inventory existing records, require the corresponding non-NULL amount and enforce symmetric bounds.
- **Regression evidence needed.** Test that a missing amount is rejected for either type and migrations preserve valid existing promotions.

### PERF-01 · P2 · Exact totals and offsets can outgrow the page

**High confidence in the query shape. Capacity risk for discovery and admin reads.** Discovery computes exact counts over eligible rows before selecting an offset page and applies substring search across the catalog. Menu reads rank effective rows for paging. Admin lists combine count and offset. The seeded plans ran quickly, with no load evidence at launch size. [Search SQL](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java#L80-L112) · [Discovery paging](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java#L135-L168) · [Item paging](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java#L280-L317) · [Admin reads](../../backend/src/main/java/com/tayyar/admin/AdminQuery.java#L60-L74)

- **Impact and root cause.** Internal database work can grow independently of returned rows. Catalog size, skew and deep pages can increase connection occupancy and tail latency.
- **Solution and complexity.** Medium. Measure current query plans first. Adopt bounded or seek-based paging and make exact counts optional where product behavior permits.
- **Regression evidence needed.** Track p95/p99, buffer reads, pool wait, ordering and concurrency at representative selectivity and projected scale.

### OPS-01 · P1 · Deploy, rollback and restore are unevidenced release gates

**High confidence in repository scope. Operational readiness gap in release infrastructure.** CI runs Maven and npm checks. Compose exposes a loopback-local backend and local database/migrator. The provider-neutral guide leaves ingress, image policy, restoration, runtime sizing and release orchestration to a future target. No checked-in target proves those gates. This does not establish the state of external infrastructure. [CI](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.github/workflows/ci.yml#L11-L52) · [Compose](../../compose.yaml) · [Backend image](../../backend/Dockerfile) · [Production contract](../docker-deployment-readiness.md#L137-L174)

- **Impact and root cause.** Passing local flows and a package build cannot demonstrate repeatable release or recoverability. The checked-in deployment contract remains a list of requirements.
- **Solution and complexity.** High. Pick one staging-equivalent target, add immutable artifacts, ingress and migration gates, enforce isolated database roles and monitoring, and rehearse backup restoration and rollout.
- **Regression evidence needed.** Deploy from clean state, run the cash journey, restore to a separate database and exercise rollout failure with agreed recovery targets.

### OPS-02 · P2 · New persisted statuses can fail old-version reads

**High confidence in code and schema. Deployment-dependent compatibility risk.** V17 and V18 introduce DELIVERY_FAILED, VOIDED and ORDER_DELIVERY_FAILED. Pre-change enums lack those values and readers parse persisted strings as enums. A small clean/upgrade migration passed. Old reads after new writes and release rollback are separate cases. [V17](../../backend/src/main/resources/db/migration/V17__support_failed_delivery_outcomes.sql#L1-L19) · [V18](../../backend/src/main/resources/db/migration/V18__notify_failed_delivery.sql#L1-L5) · [Admin mapping](../../backend/src/main/java/com/tayyar/admin/AdminQuery.java#L151-L162) · [Earlier OrderStatus](https://github.com/AhmedMagdy-GH/Tayyar/blob/fcf1177/backend/src/main/java/com/tayyar/order/OrderStatus.java)

- **Impact and root cause.** Newly failed orders or notifications can fail on old readers during mixed-version rollout or application rollback.
- **Solution and complexity.** Medium. Deploy tolerant readers before enabling writes or use a controlled compatibility-tested cutover.
- **Regression evidence needed.** Verify old/new coexistence and rollback with fixture rows containing every new value.

### OPS-03 · P2 · The tracked smoke runner uses an obsolete checkout payload

**High confidence. Verified contract defect in integration tooling.** The script posts checkout without a confirmed quote and expects 201. The current service requires quoteVersion for a new receipt. The k6 helper requests and forwards the quote. [Smoke script](full-system-smoke.ps1#L50-L58) · [Checkout guard](../../backend/src/main/java/com/tayyar/checkout/CheckoutService.java#L104-L110) · [k6 contract](../../load-tests/main.js)

- **Impact and root cause.** The tracked smoke cannot verify the current journey as written. Its request shape lagged the new production checkout contract.
- **Solution and complexity.** Low. Obtain a quote through the normal API, submit its version, and exercise replay in the smoke.
- **Regression evidence needed.** Complete the synthetic order through dispatch, verify one durable receipt on replay, and separately assert the stale quote response.

Operational strengths include separate DB identities, unprivileged backend runtime, read-only Compose root, private database networking and distinct health probes. Runtime Flyway grants are tracked once in SEC-05. The benchmark wrapper and original fixture use TRUNCATE, so the audit used an insert-only fixture and read-only plans. [Bootstrap](../../docker/postgres/init/10-create-local-roles-and-database.sh) · [k6 wrapper](../../load-tests/run.ps1#L1-L19) · [Fixture guard](../../load-tests/seed.sql#L1-L9)
