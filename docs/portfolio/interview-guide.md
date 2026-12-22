# Technical interview preparation

## 60-second project introduction

Tayyar is a food-delivery marketplace with customer, restaurant, driver and platform-administrator workspaces. I chose a Java/Spring Boot modular monolith and PostgreSQL to keep cross-domain financial and dispatch rules under one transactional boundary. The React/TypeScript frontend consumes typed, role-scoped APIs. The challenging parts were permanent idempotent checkout, concurrency, tenant isolation and ensuring a cash-delivery failure never silently corrupts payment history. The verified engineering milestone passed 330 backend and 153 frontend tests, including real PostgreSQL containers, and the four-image release scan cleared HIGH and CRITICAL findings at the approved revision. Deployment to production AWS remains a future operational milestone.

Adapt the introduction to your personal responsibilities. Be prepared to walk through actual code and tests for the decisions you owned.

## Five-minute walkthrough

1. Show the [architecture diagram](architecture.md) and explain one backend process, feature ownership, shared DB and separate migration credentials.
2. Show the [ERD](data-model.md) and explain the cart, immutable receipt, order snapshots, payment and assignment relationships.
3. Walk through the [checkout and fulfillment sequences](sequences.md). Explain losing an HTTP response, stale cart prices and a conflicting driver action.
4. Open the [synthetic demo](../../demo/README.md). Show the same order from customer, restaurant, administrator and mobile driver views and the final paid state.
5. Finish with [test, security and performance evidence](verification.md), the measured limits and the remaining production prerequisites.

## Architecture and trade-offs

**Why a modular monolith?** A purchase, payment, promotion redemption and consumed cart can be committed together. Dispatch can similarly update order, payment and assignment without distributed coordination. Modules are separated by domain packages and narrow interfaces such as `CartCheckout`, `OrderFulfillment` and `PaymentFulfillment`. A microservice split would require a reliable messaging, retry and consistency design, plus operational justification.

**How are responsibilities arranged?** REST controllers handle typed inputs and HTTP outcomes. Feature services enforce authorization, business rules and transaction scope. Repositories/JDBC stores own persistence. Dedicated read models project multi-domain data for the workspaces. Frontend route guards and feature pages coordinate query state and forms. Presentational components consume typed contracts. Server authorization is definitive.

**Why use JDBC and JPA together?** JPA suits entity-oriented identity persistence. JDBC gives explicit SQL, joins, locking and projection control for transaction-heavy aggregates and queues. Flyway is the schema writer, and Hibernate validates rather than generating tables in the runtime environment.

**How would you scale it?** Stateless application instances can share PostgreSQL-backed sessions and rate limits. Bounded queries, pagination and indexes reduce work. Start with measurement of pool occupancy, slow query plans, lock contention, request mix and p95/p99. If a domain's independent scaling needs are established, define ownership and delivery semantics before extraction.

## Business rules and data integrity

**What is the authoritative price?** The server computes effective item price, branch availability, configured zone, delivery fee, minimum order and promotion eligibility. A quote has a version. The customer confirms it, and checkout revalidates against current state. A changed quote needs reconfirmation.

**Why do you snapshot items and addresses?** Menus and saved addresses change over time. Order snapshots preserve what was actually purchased and the original delivery context; payment amount must equal the final EGP order total. Dispute and reconciliation history cannot depend on mutable catalogue or customer profile records.

**How does fulfillment work?** Cash checkout produces PLACED with PENDING cash. Restaurant operations advance ACCEPTED, PREPARING and READY_FOR_PICKUP. The administrator assigns an available driver, the driver picks up and delivers. Completion atomically sets DELIVERED, PAID, COMPLETED assignment and AVAILABLE driver. Explicit permissions, versions and transitions guard each action.

**What happens when an order is cancelled?** A customer can cancel their own PLACED order. A restaurant can reject an authorized PLACED order. New pre-dispatch closures void pending uncollected cash while retaining its amount and history. Historical pending records are reported through the cash collectibility view, without rewriting payment history. Administrator recovery has explicit state, reason and payment conditions. Collected cash requires a separate financial recovery decision.

**Why use decimal rather than floating point for money?** Financial arithmetic must reproduce exact EGP minor-unit values. Java decimal and PostgreSQL numeric values and constraints maintain nonnegative amounts, correct totals and payment/order amount relationships.

## Transactions, concurrency and idempotency

**Where is the checkout transaction boundary?** For a fresh purchase, the service locks the customer, rechecks receipts, validates and locks relevant purchase state, writes the order and immutable snapshots, creates pending payment/history, redeems an eligible promotion, consumes the cart and inserts the receipt. A failure rolls back all writes.

**What if two requests arrive with the same key?** The API first looks for a committed receipt under customer and key. The write path serializes concurrent customer checkouts and checks the receipt again after acquiring the lock. The winning purchase persists once. An exact replay receives the original response; conflicting identity for the same key is rejected. Unique constraints are the final database guard.

**What if two different keys submit the same cart?** The first confirmation consumes the cart. A second new purchase fails because the active cart/version no longer matches. A unique receipt cart reference and immutability triggers also protect against duplicate effects across instances.

**What if a response is lost or the receipt gets old?** A client can replay the original request identity. Receipt recovery has its own rate budget and can recover after a successful commit. There is no checkout replay expiration, and a consumed key never creates a second order. The retention development design preserves this guarantee.

**Why both row locks and versions?** Row locks protect server-side reads and writes across concurrent transactions. Version checks reject actions based on stale UI state. Database constraints, such as one active cart and one active assignment per driver/order, protect invariants independently of request timing. State transitions ensure the winning request is valid.

**How do you avoid partial delivery or cancellation?** Order, payment, assignment and driver transitions share the transaction where appropriate. The relevant histories and notifications commit with the business action. If a transition fails, the whole action rolls back. Admin failure recovery requires no collected cash and an audit reason.

**What is a concurrency risk to watch?** Aggregate lock ordering and hot shared rows, particularly promotions, can limit throughput or cause deadlocks if changed. Keep transactions bounded, avoid unrelated work in the critical path, test competing commands against real PostgreSQL and monitor contention.

## Security

**Why server sessions?** Same-origin browser authentication uses HttpOnly session cookies with JDBC-backed session storage, ID rotation at authentication, CSRF protection, idle and absolute expiry and an account security version. Production cookies are Secure and SameSite. A centralized session store also enables revocation across application instances.

**How do you enforce tenant isolation?** Restaurant roles are combined with membership and branch-scope checks on the actual resource. Customers access their own records; drivers see assigned deliveries or their permitted completion receipt. Composite foreign keys restrict cross-tenant references. Tests cover both valid actions and denial paths.

**How is privileged identity protected?** Staff access originates from a hashed, expiring email invitation with explicit acceptance and verified identity. Revocation updates the relevant security epoch. Production administrator access uses WebAuthn with user verification, independent credential enrollment and governed recovery proofs. Local demo authentication is explicitly development-only.

**How do you protect the database and supply chain?** The app starts with reviewed DML privileges and Flyway runs with separate migration credentials. Docker uses pinned base image digests, a frozen pnpm lockfile, verified native package-manager tooling and non-root runtime users, health checks, read-only filesystems and vulnerability gates. Actual cloud grants and ingress need staging verification.

**What about data retention and privacy?** Historical addresses, receipts and other records have sensitive or financial dependencies. The retention prototype covers policy versions, holds, dry-runs and processing/restore checks, with lifecycle execution disabled. Production periods and legal/privacy/financial approval remain pending. Permanent checkout replay remains protected.

## Testing, performance and delivery

**How did you test correctness beyond mocks?** Unit tests exercise services and controller behavior. Integration tests run against disposable Docker PostgreSQL with real Flyway migrations, transactions, triggers, locking and concurrent requests. Frontend tests verify role navigation, forms, failures and stale state. The full suite has 69 backend unit/controller, 261 integration and 153 frontend tests, plus two summary exporter tests. The demo adds a four-workspace smoke with 41 HTTP assertions.

**Give an example of a regression.** The staff assignment screen previously displayed up to 100 staff × 100 branches and lacked navigation past initial pages. Independent pagination now bounds displayed controls to 20 × 20. A regression navigates to record 101, checks the correct branch version and clamps the page after removal.

**What performance result can you defend?** Initial minified JavaScript dropped from 559.33 to 371.11 kB and gzip from 170.45 to 115.32 kB with the same locked dependencies. Lazy route loading trades upfront download for navigation-time transfer. The staff matrix's upper bound falls 96%. These measurements support bundle and rendering claims, while production throughput needs separate load evidence.

**What was the container security challenge?** The previous frontend builder included vulnerable npm-bundled tooling. The final build uses a digest-pinned Alpine base, supported Node 24, verified native pnpm with frozen lockfile, patched base packages and no npm/npx. Maven and NGINX builder/runtime changes were validated using the original CI security gate. All four images scanned with no HIGH/CRITICAL findings at the approved revision.

**What would you do before production?** Validate actual AWS release configuration, credentials/OIDC, ALB trust and HTTPS, RDS roles, real email and authenticators, incident monitoring, migration/rollback, backup/restore, accessibility and representative load. Review data retention with the designated owner and required specialists. The checked-in Terraform and tests establish preparation evidence.

## Code and evidence to have ready

| Interview topic | Repository route |
| --- | --- |
| Checkout / idempotency | [Checkout contract](../checkout.md), [CheckoutService](../../backend/src/main/java/com/tayyar/checkout/CheckoutService.java), [CheckoutIT](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java) |
| Order / payment / driver | [Order lifecycle](../order-lifecycle.md), [OrderOperationsIT](../../backend/src/test/java/com/tayyar/order/OrderOperationsIT.java), [DriverOperationsIT](../../backend/src/test/java/com/tayyar/delivery/dispatch/DriverOperationsIT.java) |
| Transactional schema | [Flyway SQL](../../backend/src/main/resources/db/migration) |
| Identity / MFA | [Identity](../identity.md), [staff invitations](../staff-invitations.md), [admin MFA](../administrator-mfa.md) |
| Frontend architecture | [Frontend](../../frontend/README.md), [contracts](../frontend-phase-3-contracts.md), [restaurant operations regression](../../frontend/src/restaurant/RestaurantOperations.test.tsx) |
| CI and container build | [Workflows](../../.github/workflows), [backend Dockerfile](../../backend/Dockerfile), [frontend Dockerfile](../../frontend/Dockerfile) |
| Measured results and limitations | [Verification](verification.md), [release-candidate review](../audit/release-candidate-review.md) |

## Questions to practice aloud

- Draw checkout on a whiteboard and show the rollback point and the replay lookup after locking.
- Explain how two drivers attempting one assignment or two requests attempting delivery cannot both win.
- Explain why cash voiding preserves the amount and payment identity and how collectible balances remain correct.
- Identify one deliberate monolith trade-off and one concrete condition for reconsidering it.
- Describe one measurable improvement, the measurement method and its limitations.
- Walk through the difference between the tested local profile and production administrator authentication and deployment prerequisites.
