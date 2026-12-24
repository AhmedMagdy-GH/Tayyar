# Backend test audit

Audited commit 691c39985d4a8aad597256092204764ac794e04a. [Batch ledger](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/backend-test-deep-progress.md) records file-level inspection. This report assesses assertion strength and test design. [Verification](verification.md) records which suites ran.

## Assessment

The suite has substantive PostgreSQL-backed integration tests through the normal HTTP entry points, with user/session changes, scoped tenant operations, optimistic conflicts, irreversible snapshot assertions, competing transactions, and rollback verification. Unit tests examine bounded domain values and transitions. Fault injection largely augments real persistence instead of replacing it. Request parser slices intentionally disable authentication and CSRF, so the real identity integration suite carries that verification. Default fixture credentials, IDs and HTTP targets are local and synthetic. Most authenticated integration harnesses configure higher auth and CSRF thresholds for fixture setup. Tests of production throttling and web edges therefore require purpose-built coverage.

### QA-01 — Generic checkout conflicts can pass without exercising the intended gate

**P2 · High confidence · Source-verified test false-positive path · Backend checkout integration**

- **Evidence and cause.** The helper obtains a quote only for expected 201 or 500 results. An unapproved request reaching the quote guard now receives a 409 QUOTE_CONFIRMATION_REQUIRED. Several tests still use unapproved requests and accept a generic 409 with unchanged database state. Availability, selected geography, minimum-order and earlier-writer checks can therefore pass when the specific enforcement before quote confirmation is missing. Some cases assert their domain error code already, such as unsupported fulfillment and price reconfirmation. The library's decision order establishes the false-positive path through source without editing or disabling business rules. [Checkout test input and helper](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java#L333-L358) · [Availability and geography cases](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java#L697-L768) · [Minimum case](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java#L770-L783) · [Earlier-writer assertion](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java#L1158-L1168) · [Quote guard](../../backend/src/main/java/com/tayyar/checkout/CheckoutService.java#L103-L110)
- **Impact.** Green integration results can conceal removal of eligibility checks or incorrect reporting of changed configuration.
- **Solution and complexity.** Small to medium. Assert the specific business error for every mutation. Capture a previously valid quote wherever it helps exercise the commit path, and retain a separate explicit missing-confirmation test. Probe the meaningful side effects as well as the returned conflict.
- **Required regression tests.** Confirm original and modified availability, geography, and minimum controls have the expected success and named failure. Coordinate before-and-after reads in the concurrency case and assert a changed price, unavailable item, or disabled serviceability yields its own expected code.

### QA-02 — Checkout tests cover replay and quota in isolation

**P2 · High confidence · Coverage gap for BE-03 · Backend checkout integration**

- **Evidence and cause.** Existing replay tests check durable response identity and one committed order. The saturated quota test does not create a committed receipt and checks a new attempt's throttle response. Checkout admission happens before durable receipt resolution. The tests do not exercise the uncertain-result case where both facts are true at once. [Committed receipt replay](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java#L479-L561) · [Quota test](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java#L1097-L1113) · [Admission order](../../backend/src/main/java/com/tayyar/checkout/CheckoutController.java#L40-L59) · [Business finding BE-03](backend.md#be-03--p2--checkout-attempt-limits-delay-access-to-a-committed-receipt)
- **Impact.** A user uncertain whether checkout completed can remain blocked from resolving their confirmed purchase without a failed regression.
- **Solution and complexity.** Medium together with BE-03. Test that a committed receipt retains a safe recovery budget while new commands remain subject to quota.
- **Required regression tests.** Start with a successful committed purchase. Exercise the same idempotency key with its original input at exhausted creation quota. Check receipt identity, unchanged row counts and rejection of a different command using the original key.

### QA-03 — Some race tests can leave executors waiting after a failed assertion

**P3 · High confidence · Test-harness reliability risk · Backend cart and identity tests**

- **Evidence and cause.** Some CartIT races submit tasks that wait on a latch. Pool shutdown occurs only after readiness and result assertions. A readiness assertion can fail before opening the gate or disposing the pool. IdentityIT uses unbounded Future.get in the concurrent registration case. Test HTTP builders in these files do not set explicit per-request deadlines. [Cart race](../../backend/src/test/java/com/tayyar/cart/CartIT.java#L682-L716) · [Other Cart race and cleanup](../../backend/src/test/java/com/tayyar/cart/CartIT.java#L717-L813) · [Identity HTTP helper](../../backend/src/test/java/com/tayyar/auth/IdentityIT.java#L58-L85) · [Concurrent registration](../../backend/src/test/java/com/tayyar/auth/IdentityIT.java#L342-L381)
- **Impact.** An infrastructure failure or a regression can strand workers until the outer job/session limit, obscuring the actual assertion or timeout.
- **Solution and complexity.** Small. Adopt consistently bounded HTTP request and future deadlines, release latches in finally blocks and guarantee cleanup. Consolidate the frequently duplicated local test HTTP mechanics only where cookie/CSRF semantics stay explicit.
- **Required verification.** A deliberately failing readiness or response assertion should finish within the documented suite deadline and emit the cause with no remaining worker.

### QA-04 — Test-only Flyway grants hide a production-role drift path

**P2 · High confidence · Test-environment mismatch supporting SEC-05 · Backend migration and release verification**

- **Evidence and cause.** The PostgreSQL test base loads an extra migration alongside the production migrations. The extra migration revokes Flyway history privileges from the application role. BackendApplicationIT checks the resulting test role. The production bootstrap grants default DML to migration-owned tables, including history as created. [Test migration selection](../../backend/src/test/java/com/tayyar/support/PostgresIntegrationTest.java#L19-L37) · [Test-only revoke](../../backend/src/test/resources/db/foundation-test/V1000__create_foundation_probe.sql#L1-L6) · [Privilege test](../../backend/src/test/java/com/tayyar/BackendApplicationIT.java#L68-L84) · [Production bootstrap](../../docker/postgres/init/10-create-local-roles-and-database.sh#L38-L48) · [Security finding SEC-05](security.md#sec-05--runtime-database-permissions-include-migration-history-writes)
- **Impact.** The passing permission test establishes the behavior of the extra test migration, not the deployed grants by themselves.
- **Solution and complexity.** Medium alongside SEC-05. Validate the release bootstrap and Flyway path with a runtime role from the actual deployment contract. Keep a separate test probe migration for transactional behavior if useful.
- **Required regression tests.** Use a clean isolated database and an upgrade database with production-equivalent role defaults. Verify history permissions through the catalog without modifying the table. Assert the runtime role retains normal application DML.

## Follow-up coverage targets

- Validate matching backend and browser behavior for address profile plus zone persistence, completion retries, customer terminal-state polling, admin recovery and filtered pagination as in the [frontend audit](frontend.md). Backend integration tests cannot establish the UI's composite workflow.
- Treat fixture-scale SQL plans and JdbcTemplate counts as regression signals. Run representative data-distribution and edge topology checks before using them as production capacity evidence.
- Prefer positive controls and exact domain error assertions for named guards. Use database-aware phase evidence for critical lock-order tests, following the branch staff lock test and snapshot-stage capture patterns.
