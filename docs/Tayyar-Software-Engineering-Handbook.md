# Tayyar: Complete Software Engineering and System Architecture Handbook

**Engineering reference · Portfolio MVP · Verified implementation baseline `131ead2`**

Tayyar connects customers, restaurant teams, delivery drivers, and platform administrators through a complete cash-on-delivery workflow. This handbook explains the operating model, the engineering decisions that keep it consistent, and the evidence behind the claims.

Chapters 1–4 describe the system and technology stack. Chapters 5–13 document implementation and verification. Chapters 14–18 record measured performance, engineering decisions, readiness boundaries, and the order lifecycle. An [engineering cheat sheet](Tayyar-Engineering-Cheat-Sheet.md) summarizes the core mechanics.

## Contents

1. [Project overview](#1-project-overview)
2. [Software architecture](#2-software-architecture)
3. [System design](#3-system-design)
4. [Technology stack](#4-technology-stack)
5. [Backend engineering](#5-backend-engineering)
6. [Frontend engineering](#6-frontend-engineering)
7. [Database engineering](#7-database-engineering)
8. [Software engineering principles](#8-software-engineering-principles)
9. [Design patterns](#9-design-patterns)
10. [Business logic and domain design](#10-business-logic-and-domain-design)
11. [Security engineering](#11-security-engineering)
12. [Testing and quality assurance](#12-testing-and-quality-assurance)
13. [DevOps and infrastructure](#13-devops-and-infrastructure)
14. [Performance and scalability](#14-performance-and-scalability)
15. [Reliability and maintainability](#15-reliability-and-maintainability)
16. [Engineering decisions and trade-offs](#16-engineering-decisions-and-trade-offs)
17. [Operational readiness and project boundaries](#17-operational-readiness-and-project-boundaries)
18. [Complete system walkthrough](#18-complete-system-walkthrough)

[Glossary](#glossary) · [Repository references](#repository-references)

## 1. Project overview

### Business problem and scope

A delivery marketplace must coordinate price, availability, preparation, dispatch, and cash collection across people who work independently. A meal can be unavailable at one branch and orderable at another, a customer's delivery address can change after purchase, and a network timeout can obscure whether an order was placed. Tayyar gives every actor a scoped view of one shared order and makes the server authoritative for consequential actions.

| Actor | Responsibilities |
| --- | --- |
| Customer | Browse branches and menus, manage addresses and a cart, approve a cash quote, place and track an order, cancel when eligible, review delivered orders, save favorites, and read notifications. |
| Restaurant owner and staff | The owner manages branch operations, menus, and staff access. Assigned staff work the order queue for the branches in their grant. |
| Driver | Set availability, view the assigned delivery, confirm pickup, confirm cash collection and delivery, and retrieve a completion receipt. |
| Administrator | Review restaurant applications, manage operational account or restaurant states, provision and assign drivers, and handle supported order recovery or audit workflows. |

Functional requirements include branch-specific prices, serviceability, one active cart per customer, explicit order transitions, and cash accounting. Non-functional requirements include transactional integrity, bounded reads, role and tenant isolation, auditable money movement, recoverable retries, keyboard usability, and reproducible evaluation. Performance figures in this book are measurements from a scoped verification environment.

The portfolio MVP demonstrates platform-operated cash delivery in EGP. Online payments, live GPS, traffic-based ETA, and restaurant-operated fulfillment completion are outside the demonstrated scope. GitHub Pages serves documentation. Docker runs the application. See [architecture and product scope](portfolio/architecture.md), [demo](../demo/README.md), and [acceptance evidence](qa/mvp-acceptance.md).

### Figure 1 · C4 system context

```mermaid
flowchart TB
    CU["Customer"] -->|"Finds and orders food"| T["Tayyar marketplace"]
    RE["Restaurant owner or staff"] -->|"Manages branches and prepares orders"| T
    DR["Assigned driver"] -->|"Picks up, collects cash, and delivers"| T
    AD["Platform administrator"] -->|"Reviews, dispatches, and supports"| T
    T -.->|"Configured mail adapter"| MAIL["Transactional email provider"]
```

## 2. Software architecture

### Containers and responsibility boundaries

A modular monolith keeps one backend deployment while dividing code by business capability. An HTTP controller coordinates input and delegates. An application service enforces the use case, owns its transaction, and calls narrowly scoped feature interfaces. Repositories and JDBC stores persist data. Read models shape data for a consumer without gaining the authority to perform that consumer's writes.

Dependencies generally run from transport through services to domain rules and persistence contracts. The application uses Spring annotations and some infrastructure types in feature packages. Its boundaries are therefore visible and useful without claiming strict dependency inversion across the entire codebase. Read-side joins deliberately couple projections to a public schema contract. Field and migration changes require compatibility review.

A broker-backed microservice split could isolate deployments and scaling, but it would turn order, payment, and dispatch consistency into cross-service coordination. A single undifferentiated service would have simple deployment at the cost of unclear ownership. Tayyar's trade-off favors explicit local transactions and a small operational footprint. Extracting a service would require a measured bottleneck or an independent availability or ownership need.

### Figure 2 · C4 containers

```mermaid
flowchart TB
    ACT["Four actor workspaces"] --> UI["Browser application · React and TypeScript"]
    UI -->|"Same-origin HTTP"| GW["Demo web container · NGINX"]
    GW -->|"API proxy"| API["API container · Java and Spring Boot"]
    API -->|"JDBC / JPA and session storage"| PG[("PostgreSQL")]
    FLY["One-shot Flyway migration task"] --> PG
    SEED["Demo-only synthetic seed task"] --> PG
    API -.->|"Configured profile"| EMAIL["Transactional email adapter"]
```

The hosted AWS routing design uses an HTTPS load balancer to route frontend and API requests to separate services. The diagram represents the verified local demo, where NGINX proxies the API. Repository references include [module ownership and runtime topology](portfolio/architecture.md), [backend packages](../backend/src/main/java/com/tayyar), and [Compose](../demo/compose.yaml).

## 3. System design

### High-level design

The browser handles navigation, form entry, and display. Same-origin requests reach Spring Security and the REST controller. The server derives identity from the session, checks roles and resource scope, then validates and executes a domain command. PostgreSQL commits the authoritative state. The UI applies the response or fetches current state, so a local cache cannot silently decide eligibility, prices, or settlement.

### Low-level design

Checkout is a concrete example of the separation. The controller validates request shape and key, and can return a matching committed receipt. A new purchase locks the customer aggregate before checking the receipt again. It then prepares current cart, address, serviceability, and promotion terms. The confirmed quote version must match. Order, snapshots, payment, permitted promotion redemption, consumed cart, and receipt commit together. A later retry with the same customer, key, and request identity returns the original committed checkout summary. A changed request conflicts. A failed transaction has no committed receipt.

Optimistic version checks expose stale user intent. Pessimistic locks serialize contenders for a row during a transaction. Database keys and constraints remain the last line of defense across application instances. Read committed isolation is explicit on checkout and grants statement-level visibility of committed rows. The aggregate locks and revalidation are what protect shared invariants.

### Figure 3 · C4 backend component view

```mermaid
flowchart TB
    HTTP["Transport and session security"] --> CT["Feature controllers and DTO validation"]
    CT --> CO["Checkout service"]
    CT --> OP["Order and fulfillment services"]
    CO --> TERMS["Cart, serviceability and promotion contracts"]
    CO --> WR["Order and payment commands"]
    OP --> WR
    OP --> HIST["History and notification writers"]
    TERMS --> DATA[("PostgreSQL")]
    WR --> DATA
    HIST --> DATA
```

### Figure 4 · Checkout purchase and replay

```mermaid
sequenceDiagram
    participant C as Browser
    participant A as Checkout API
    participant S as Checkout service
    participant P as PostgreSQL
    C->>A: Request quote
    A->>S: Resolve terms and eligibility
    S->>P: Read current terms
    A-->>C: Totals and quote version
    C->>A: Confirm with attempt key
    A->>S: Apply or replay
    S->>P: Lock customer and check receipt
    alt Receipt matches
        P-->>S: Return original outcome
    else Eligible new purchase
        S->>P: Write purchase and receipt
        P-->>S: Commit
    end
    A-->>C: Summary or reviewable conflict
```

An order models the service lifecycle, a payment models financial state, and an assignment models dispatch. They have different meanings and sometimes change together. The allowed steps are illustrated in Chapter 10. The server uses conflict refresh rather than guessing whether another actor succeeded. See [checkout contract](checkout.md), [CheckoutService](../backend/src/main/java/com/tayyar/checkout/CheckoutService.java), and [order lifecycle](order-lifecycle.md).

## 4. Technology stack

| Technology | Role and benefit | Cost and reasonable alternative |
| --- | --- | --- |
| Java 21 and Spring Boot 4.1 | Typed domain code and established MVC, validation, security, configuration, and transaction integration. | Framework conventions need explicit tests. Quarkus or a smaller JVM HTTP stack would offer different runtime and dependency trade-offs. |
| React 19, TypeScript, and Vite | Component composition joins four browser experiences. TypeScript records transport shapes and Vite produces route chunks. | Client contracts need runtime validation and sound cache ownership. Server-rendered templates could reduce JavaScript but make highly interactive workspaces more server-centric. |
| React Router, TanStack Query, React Hook Form, Zod | Navigation, asynchronous server state, and local form validation each have a defined owner. | Cache keys and invalidation require coordination. Manual fetch or a single general-purpose store would put more lifecycle logic in feature code. |
| PostgreSQL 18 | Relational constraints, exact numeric types, transactional locks, expressive SQL, and durable sessions fit the invariants. | Shared writes create contention points. A document database would require a different model for relational and cross-aggregate guarantees. |
| Spring Data JPA and JDBC | JPA supports versioned configuration aggregates. JDBC provides explicit query shape, joins, and locked transition statements. | Two persistence styles require clear ownership. A uniform approach such as jOOQ would trade convention for SQL-first consistency. |
| Flyway | Ordered SQL migrations make schema history and release evidence reproducible. | Destructive or locking migrations still require deliberate rollout. Liquibase could offer a different change model. |
| Docker, Compose, and NGINX | Repeatable image builds and an isolated multi-container demonstration with a same-origin gateway. | Local Compose is a single-host verification model. Platform orchestration becomes relevant with real deployment requirements. |
| GitHub Actions, Maven, pnpm, and Trivy | Reproducible build, test and scan gates close to each revision. | An external CI service could provide different worker policies. Scanner results remain tied to advisory data at scan time. |
| Terraform | Version-controlled planned topology and mocked plan tests describe a potential AWS environment. | Provider and lifecycle constraints still need staging evidence. CloudFormation or CDK would retain AWS coupling using a different authoring model. |

See the [backend build](../backend/pom.xml), [frontend manifest](../frontend/package.json), [Docker images](../frontend/Dockerfile), [workflow definitions](https://github.com/AhmedMagdy-GH/Tayyar/tree/131ead22dd10ade19bf9f967f9d3bd6fc8729230/.github/workflows), and [public operational design](aws-operations.md).

## 5. Backend engineering

### From a request to durable business state

Controllers receive route and payload data and map responses to typed DTOs. Jakarta Validation catches structural defects such as missing or oversized fields. A feature service also checks semantic facts such as actor eligibility, branch availability, legal state transitions, and stale versions. DTOs form the wire contract. Entities and persistence rows may contain fields that are irrelevant or inappropriate for that contract.

Spring builds services and passes dependencies into constructors. This implements inversion of control over object creation and makes a collaborator visible at the injection point. Domain rule classes centralize state and amount constraints. A repository is appropriate for versioned configuration entities. A JDBC store is appropriate where the business depends on an explicit projection, locked read, or guarded write.

REST names expose resources and intentional business actions. A 400 signals malformed or unsupported input, 401 requires authentication, 403 denies an authenticated role, 404 can hide a resource outside the actor's scope, and 409 asks the client to reconcile with current state. Error handlers return safe error information while request correlation helps support investigation. Audit records preserve the actor, transition, time, and applicable reason with the business write.

### Figure 5 · Backend engineering structure

```mermaid
flowchart TB
    H["HTTP filter chain · identity and correlation"] --> C["Controller · DTO and validation"]
    C --> S["Use-case service · scope and transaction"]
    S --> R["Domain policies · permitted transitions"]
    S --> X["Narrow sibling-feature contracts"]
    S --> D["Repository / store · persistence"]
    S --> A["Audit, notification, and read projections"]
    D --> P[("PostgreSQL")]
    A --> P
```

Configuration is profile- and environment-driven. Flyway owns schema changes and Hibernate validates the schema. The release migration identity and runtime identity have separate responsibilities. Security enforcement takes place in the filter chain and at the resource or service boundary. See [identity](identity.md), [order operations](order-operations.md), [production hardening](production-hardening.md), and [separated migration/runtime design](docker-deployment-readiness.md).

## 6. Frontend engineering

### State ownership and workspace composition

The root route tree loads workspaces and some customer routes lazily. Customer, restaurant, driver, and administrator features compose an application shell, route guards, forms, query hooks, and reusable controls. React state owns interaction details such as dialog visibility. React Hook Form tracks form state, and Zod checks client-side structure. TanStack Query owns remote data and refreshes it after relevant mutations. The API adapter applies typed contracts and cookie/CSRF behavior. The session boundary and scoped cache cleanup reduce accidental reuse of private data across accounts.

During checkout the UI requests an authoritative quote and preserves the attempt identity across an uncertain response. A server conflict keeps the user's next action explicit. Lists distinguish loading, empty, error, and success states. Mobile layouts and keyboard interactions are part of the acceptance evidence. Focus returns after supported modal dismissal, and the order confirmation heading receives focus after it becomes available. Client-side guards improve navigation. Backend role and scope checks protect the resource itself.

### Figure 6 · Frontend architecture

```mermaid
flowchart TB
    ROOT["Route tree and session boundary"]
    ROOT --> CU["Customer pages"]
    ROOT --> RE["Restaurant workspace"]
    ROOT --> DR["Driver workspace"]
    ROOT --> AD["Administrator workspace"]
    CU & RE & DR & AD --> UI["Forms, dialogs and feature UI"]
    UI --> Q["Query keys, cache and mutation invalidation"]
    Q --> API["Typed API adapters and CSRF-aware client"]
    API --> BE["Same-origin backend"]
```

Lazy routes reduce initial download costs. Bounded pages reduce rendering pressure and permit access to later records. A serious regression test checks meaningful behavior such as blocked controls or focus restoration, which snapshots alone cannot demonstrate. See [frontend module map](portfolio/architecture.md#frontend-module-ownership), [route tree](../frontend/src/app/App.tsx), [frontend contracts](frontend-phase-3-contracts.md), and [browser acceptance](qa/mvp-acceptance.md#browser-and-responsive-verification).

## 7. Database engineering

### Relational design and durability

A primary key gives a row a stable identity. A foreign key requires a referenced identity to exist. A composite key can also prove that a relationship belongs to the same restaurant or purchase context. For example, a branch override cannot point at an item from a different restaurant, and a payment's order, currency, and amount must agree with the referenced order. Unique and partial unique indexes express invariants such as one active cart per customer or one live assignment per order and driver. Required fields and CHECK constraints bound the valid value space.

Menu entries, user profiles, and live addresses are modeled separately so that one fact can be updated at its source. The purchase is deliberately denormalized into immutable snapshots for fulfillment and support. Repricing a menu item or removing a saved address must not change a purchase. Checkout receipts preserve request identity, including the old saved-address identifier, without an address FK that would block removal of the live address.

### Figure 7 · Core purchase ERD

```mermaid
erDiagram
    USERS ||--o{ CARTS : owns
    BRANCHES ||--o{ CARTS : selects
    CARTS ||--o{ CART_ITEMS : contains
    USERS ||--o{ ORDERS : places
    RESTAURANTS ||--o{ ORDERS : receives
    BRANCHES ||--o{ ORDERS : fulfills
    ORDERS ||--o{ ORDER_ITEMS : snapshots
    ORDERS ||--o| ORDER_ADDRESS_SNAPSHOTS : snapshots
    ORDERS ||--o{ PAYMENTS : records
    CARTS ||--o| CHECKOUT_RECEIPTS : consumes
    ORDERS ||--o| CHECKOUT_RECEIPTS : records
    PAYMENTS ||--o| CHECKOUT_RECEIPTS : records
    ORDERS ||--o{ DELIVERY_ASSIGNMENTS : tracks
    DRIVER_PROFILES ||--o{ DELIVERY_ASSIGNMENTS : serves
```

### Figure 8 · Catalogue and tenant ERD

```mermaid
erDiagram
    USERS ||--o{ RESTAURANT_MEMBERSHIPS : holds
    RESTAURANTS ||--o{ RESTAURANT_MEMBERSHIPS : scopes
    RESTAURANTS ||--o{ BRANCHES : owns
    RESTAURANT_MEMBERSHIPS ||--o{ BRANCH_STAFF_ASSIGNMENTS : authorizes
    BRANCHES ||--o{ BRANCH_STAFF_ASSIGNMENTS : scopes
    RESTAURANTS ||--o| RESTAURANT_MENUS : configures
    RESTAURANT_MENUS ||--o{ MENU_CATEGORIES : groups
    MENU_CATEGORIES ||--o{ MENU_ITEMS : contains
    MENU_ITEMS ||--o{ BRANCH_MENU_ITEM_OVERRIDES : customizes
    BRANCHES ||--o{ BRANCH_MENU_ITEM_OVERRIDES : applies
    CITIES ||--o{ DELIVERY_ZONES : groups
    DELIVERY_ZONES ||--o{ BRANCH_DELIVERY_ZONES : serves
    BRANCHES ||--o{ BRANCH_DELIVERY_ZONES : serves
    USERS ||--o{ CUSTOMER_ADDRESSES : owns
    DELIVERY_ZONES o|--o{ CUSTOMER_ADDRESSES : selects
```

The figures emphasize cardinalities that matter to ordering. The [physical relationship catalog](#physical-relationship-catalog) covers every application table created by migrations V1–V25, primary keys and declared foreign keys, including histories and access tables. Logical-only identifiers and views are called out separately. For exact SQL and constraints, see [Flyway migrations](../backend/src/main/resources/db/migration) and the [existing ERD reference](portfolio/data-model.md).

### Query paths, isolation and change management

Indexes should be justified by a filter, sort, or invariant. A partial unique index is both a business safeguard and a targeted lookup aid. Queue queries restrict tenant and state, sort deterministically, and return bounded pages. Deep offset pages can still scan and skip considerable work. Explicit transaction scopes align locks with the writes they protect. A repeatable-read order-detail transaction supports a coherent view across its component reads, while checkout uses read committed with explicit locks.

Flyway records ordered migration success and is the schema writer. Treat locks, validation costs, and preceding-version compatibility as release concerns. Status and audit histories preserve the progression and reasons for decisions. The approved retention prototype has versioned policy, holds, and dry-run design. Runtime deletion, archive, and redaction remain disabled. Checkout replay identity must remain durable, including through any future lifecycle policy. See [retention design](audit/data-retention-policy.md) and [migration readiness](docker-deployment-readiness.md).

## 8. Software engineering principles

| Principle | What it means and how Tayyar applies it |
| --- | --- |
| Single responsibility | Give a unit one reason to change. Quote orchestration, order rules, and payment rules live in separate feature units. Orchestration still changes when a business step is added or removed. |
| Open/closed | Prefer stable contracts with extension points for independent variation. The transactional email port admits different adapters. The finite order state graph intentionally changes when a new business transition is introduced. |
| Liskov substitution | Implementations of a contract preserve its behavior and caller expectations. The email adapter reports delivery outcomes through one contract. Simulation describes a different outcome, so callers may not infer that mail was sent. Inheritance is sparse in the business core. |
| Interface segregation | Consumers depend on the operations they need. Cart checkout and fulfillment interfaces narrow the exposed cross-feature behavior. Some feature services own multiple commands within the same capability. |
| Dependency inversion | Depend on a stable abstraction when it protects a boundary. Fulfillment and email collaborators show this intent. Some features depend directly on concrete stores or framework APIs, so application is partial. |
| DRY | Keep business knowledge in one authoritative place. Payment transitions and the cash collectibility view centralize decisions that several callers consume. Similar DTOs may intentionally remain separate when callers evolve independently. |
| KISS and YAGNI | Choose the simplest design that satisfies current requirements and delay speculative features. A local transaction resolves present needs. Card settlement, GPS, and distributed workflows would add new requirements and failure modes. |
| Separation, encapsulation and abstraction | Route guards, services, access policies, and stores each enforce an appropriate boundary. Explicit transition methods prevent arbitrary status editing. |
| Composition over inheritance | Compose collaborators and UI components. React component composition and constructor-injected services avoid building a fragile inheritance hierarchy. |
| Cohesion and coupling | Group related behavior by business capability, and limit what travels between them. Query projections intentionally depend on relational shape, and cross-feature fulfillment keeps some shared schema coupling. |
| Clean Code and Clean Architecture | Meaningful identifiers and explicit policies support review. Framework integration and shared DB types make this layered modular code, with selected clean-architecture ideas rather than total framework independence. |
| Dependency management | Pin build dependencies, keep a reviewable lockfile, and verify build/runtime images. Advisory results need reevaluation as dependencies and vulnerability databases change. |

Evidence includes [CartCheckout](../backend/src/main/java/com/tayyar/cart/CartCheckout.java), [OrderFulfillment](../backend/src/main/java/com/tayyar/order/OrderFulfillment.java), [email port](../backend/src/main/java/com/tayyar/email/TransactionalEmailDelivery.java), [payment rules](../backend/src/main/java/com/tayyar/payment/PaymentRules.java), and the [architecture report](portfolio/architecture.md).

## 9. Design patterns

Patterns are recurring solutions with costs. The examples below name concrete implementations and plausible alternatives.

| Pattern or idiom | Problem and implemented solution | Benefit, cost and alternative |
| --- | --- | --- |
| Modular monolith | Coordinate four roles and shared transactional data. Feature packages and narrow APIs run inside one backend. | Easy local deployment and consistency, coupled release cadence. Independently owned services would trade that for network and transaction complexity. |
| Application service | Coordinate process steps spanning entities and stores. Checkout and fulfillment services express the sequence and own transaction scope. | One visible boundary, with risk of service growth. A domain model can absorb isolated rules but cannot remove the need to coordinate a multi-aggregate write. |
| Repository and query projection | Separate persistence from business commands and shape bounded reads. JPA repositories coexist with explicit JDBC query models. | Clear access paths and optimized SQL, with duplicated schema knowledge when shapes overlap. A uniform mapper is an alternative. |
| Data transfer object | Protect wire contracts from internal rows and entities. Action-specific request/response DTOs define a stable boundary. | Validation and selective disclosure, with mapping overhead. Exposing entities would couple API evolution to storage. |
| Adapter | Keep provider delivery details out of invitation rules. A transactional email interface selects configured or simulated delivery behavior. | Local testing and provider substitution, with provider capabilities hidden behind a narrow contract. Direct provider calls couple business logic to vendor semantics. |
| Explicit state machine | Prevent arbitrary mutations on a lifecycle. Order and payment policies validate source, target, and reason. | Verifiable transitions, with additional graph and concurrency tests. A general workflow engine would add deployment and metadata complexity. |
| Immutable snapshot and durable receipt | Preserve historical truth and replay a committed outcome after a lost response. Order snapshots and checkout receipts retain purchase identity. | Stable support and retry safety, at a persistent storage cost. Recomputing from mutable current data would erase purchase context. |
| Read/write separation | Support, driver and storefront views use consumer-oriented query projections while commands own writes. | Targeted read optimization inside one database. Separate read stores could scale independently but introduce asynchronous propagation and lag. |

Evidence includes [checkout](checkout.md), [repository module map](portfolio/architecture.md), [delivery operations](driver-operations.md), and [data model](portfolio/data-model.md).

## 10. Business logic and domain design

### Order, payment and assignment

A customer orders from one branch and confirms an authoritative quote before a cash-pending order is placed. Branch stock indicators, hours, eligibility, current prices, fees, minimum merchandise amount and promotion eligibility participate in quote preparation. A branch switch that would replace a cart requires an explicit decision. Promotion limits and the final redemption slot are enforced transactionally. Approval of a quote never implies a successful purchase until the server commits.

Restaurant operators accept a placed order, start preparation, and make it ready. Platform dispatch allocates an eligible available driver. Pickup moves the order into delivery. Delivery records paid cash, a completed assignment, and restored driver availability together. A completion receipt helps reconcile a response that was lost.

Customer cancellation and restaurant rejection are scoped application commands for a placed order. Both void eligible uncollected pending cash and preserve amount and history. Platform pre-dispatch cancellation and failed-delivery recovery have separate eligibility rules and inputs. The recovery workflow protects against voiding cash that was already collected. Promotion restoration is an explicitly qualified recovery action, not a side effect of every cancellation. The collectibility view preserves the original amount while returning zero collectible cash for voided or closed orders. It flags legacy closed orders with pending cash without rewriting them.

### Figure 9 · MVP order state machine

```mermaid
stateDiagram-v2
    [*] --> PLACED: Cash checkout
    PLACED --> ACCEPTED
    PLACED --> CANCELLED: Customer
    PLACED --> REJECTED: Restaurant
    ACCEPTED --> PREPARING
    PREPARING --> READY_FOR_PICKUP
    READY_FOR_PICKUP --> OUT_FOR_DELIVERY: Driver pickup
    OUT_FOR_DELIVERY --> DELIVERED: Cash collected
    ACCEPTED --> CANCELLED: Platform eligibility
    PREPARING --> CANCELLED: Platform eligibility
    READY_FOR_PICKUP --> CANCELLED: Platform eligibility
    READY_FOR_PICKUP --> DELIVERY_FAILED: Eligible recovery
    OUT_FOR_DELIVERY --> DELIVERY_FAILED: Eligible recovery
```

Internal order foundations include additional transitions for payment-related states. The diagram emphasizes reachable cash MVP commands and distinguishes application-level eligibility from generic status foundations. Staff onboarding is a separate flow: invitations identify a restaurant and chosen branches, acceptance checks identity and invitation state, and fulfillment checks current verified branch scope. Notifications are durable in-app records for supported events, scoped to their recipient.

See [order lifecycle](order-lifecycle.md), [driver operations](driver-operations.md), [promotions](module-15-promotions.md), [staff invitations](staff-invitations.md), [notifications](module-16-notifications.md), and [collectibility view](../backend/src/main/resources/db/migration/V25__report_cash_payment_collectibility.sql).

## 11. Security engineering

### Authentication, authorization and trust

Authentication establishes identity. Authorization determines allowed operations on a resource. Tayyar uses server-side JDBC sessions and BCrypt password verification, with CSRF checks on relevant cookie-authenticated mutations. Session validity incorporates account state, security version and lifetime. Role access is combined with scope: a customer owns the order or address, restaurant staff have verified branch access, and a driver needs the relevant assignment. Administrator production-profile authentication requires WebAuthn proof with appropriate origin configuration. The local demo uses a scoped profile with synthetic accounts and simulated email.

### Figure 10 · Authentication and authorization

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as Security and session boundary
    participant S as Feature service
    participant D as PostgreSQL
    B->>F: Submit sign-in with CSRF context
    F->>D: Verify identity and account status
    opt Production administrator path
        B->>F: Complete WebAuthn ceremony
    end
    F-->>B: Session for authenticated identity
    B->>F: Request resource using session
    F->>D: Check current validity and privileges
    F->>S: Authorized route and actor
    S->>D: Verify ownership, assignment or tenant grant
    S-->>B: Scoped response or denial
```

### Figure 11 · Security trust boundaries

```mermaid
flowchart TB
    U["Untrusted browser input"] -->|"Cookie, CSRF, typed requests"| G["HTTP edge"]
    G -->|"Validate and authenticate"| A["Application trust boundary"]
    A -->|"Resource role and scope checks"| D["Feature services"]
    D -->|"Runtime DML identity"| P[("Private PostgreSQL boundary in hosted design")]
    M["Migration task"] -->|"Separate schema identity"| P
    D -.->|"Managed configuration"| E["External email provider"]
```

| Threat category | Implemented mitigation and validation boundary |
| --- | --- |
| Broken access control | Server role, resource scope, branch grants, and driver ownership are verified independently of UI navigation. |
| Session misuse and cross-site requests | Server-side revocation, protected cookie configuration, bounded sessions, production WebAuthn for administrators, and CSRF-aware clients protect applicable flows. |
| Injection and invalid input | Use typed input, bound query values, allowlisted filters, and explicit workflow validation. Real PostgreSQL tests cover storage behavior. |
| Sensitive data disclosure | Use role-specific projections, safe API errors, audit scope, and minimal logging. Keep deployment secrets in external runtime configuration. |
| Dependency and container risk | Frozen dependencies, pinned build inputs, separate scan gates, and non-root/read-only runtime checks provide revision-specific evidence. |
| Boundary assumptions | Real HTTPS, email delivery, authenticator enrollment and recovery, cloud identities, network controls, restore drills and operational monitoring await staged validation. |

Testing verifies controls on supported profiles and scenarios. No production credentials, policy internals, or account records are needed to understand the design. See [identity](identity.md), [administrator MFA](administrator-mfa.md), [trusted ingress](trusted-ingress.md), and [production hardening](production-hardening.md).

## 12. Testing and quality assurance

| Evidence layer | What it verifies | Boundary |
| --- | --- | --- |
| Unit and controller tests | Domain rules, DTO validation, API statuses, and isolated behavior. | A mocked persistence boundary cannot prove SQL or locking semantics. |
| PostgreSQL Testcontainers | Applies real migrations and checks constraints, permissions, transitions, concurrency, and consistency with PostgreSQL. | It models test fixtures, not production scale or managed database operation. |
| Frontend Vitest and Testing Library | Verifies role navigation, query behavior, editing, and recovery from a user-facing perspective. | A DOM simulator cannot fully prove CSS hit testing, native zoom, or browser-specific reflow. |
| Browser acceptance and Docker smoke | Exercises actual packaged services, workspaces, cash ordering, and responsive interaction. | Physical accessibility hardware, real mail, and some high-cardinality workflows remain outside the live sample. |
| Security and performance verification | Scans lockfile/images and records synthetic measurements and observed failure states. | Scanner success and local latency are bounded in time and scope. |

### Five acceptance defects and lessons

1. Menu artwork intercepted pointer input. The fix makes decorative artwork pointer-transparent, and the browser test performs actual add, increase, decrease, and remove clicks.
2. An operations-only account saw customer controls and produced forbidden requests. Customer-capability checks now gate those reads and controls, with live browsing and component coverage.
3. A delayed receipt left keyboard focus on the document. An effect moves focus when confirmation becomes ready.
4. A Firefox application description inherited an action-row rule at narrow widths. Explicit classes and wrapping preserve content at 320 and 390 CSS pixels.
5. The active-order queue exposed unsupported terminal filters. The UI now offers supported active states, verified against the owner and staff routes.

Timing flakes were reproduced and settled in test setup without altering assertions or timeouts. On merged `131ead2`, CI passed **154 frontend**, **69 backend unit/controller**, and **261 PostgreSQL integration** tests. Docker verification passed **41 HTTP assertions**, the four authenticated workspaces, and **25 migrations**. The earlier local navigation matrix passed **780 of 780** on the recorded revision across Chrome, Edge, and Firefox. A later targeted run verified the queue change, and Chromium native zoom verified the named sample pages. The two runtime scans and lockfile audit passed on the merged revision. Both builder scans passed on the identical approved PR tree.

See [acceptance scenarios](qa/mvp-acceptance.md), [merge CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510099737), [Docker demo](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510099630), and [approved builder scans](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51503135635).

## 13. DevOps and infrastructure

A topic branch and reviewable commits establish a candidate. GitHub Actions verifies it through Maven, PostgreSQL containers, frontend lint/test/build, the isolated demo, and a release preflight. The acceptance merge preserved the topic history with a merge commit. The public Pages build renders static docs from main. The workflows that would publish images or perform AWS rollout require explicit dispatch and were outside this verification.

### Figure 12 · Docker Compose topology

```mermaid
flowchart TB
    B["Developer browser"] -->|"Loopback gateway"| W["NGINX and frontend assets"]
    W -->|"Private Compose service network"| A["Spring Boot backend"]
    A -->|"Runtime role"| P[("PostgreSQL")]
    P --> V[("Named demo data volume")]
    P -->|"Healthy"| M["Flyway migration task"]
    M -->|"Successful migration"| S["Synthetic seed task"]
    S -->|"Successful seeding before readiness"| A
```

A container is a running instance of an image. Health checks assess readiness, while a named volume outlives a service restart. The demo stack uses a private service network and one loopback-facing port. The seed re-run checks the expected fixture and preserves existing demo history. The normal development entry point instead uses the root Compose stack and Vite for local frontend iteration.

### Figure 13 · CI and release pathway

```mermaid
flowchart TB
    PR["Topic branch and pull request"] --> CI["Application CI · frontend and PostgreSQL tests"]
    PR --> DEMO["Isolated Docker demo and browser checks"]
    PR --> G["Non-deploying release preflight"]
    G --> SCAN["Lockfile and image scans · restricted runtime"]
    G --> TF["Terraform validate and mocked plans"]
    CI & DEMO & SCAN & TF --> REV["Reviewed merge to main"]
    REV --> REP["Post-merge CI and demo"]
    REV --> PAGES["Static GitHub Pages rebuild"]
    REV -.-> STAGE["Separate staging approval and evidence"]
```

| Environment | Verified scope |
| --- | --- |
| Local | Developer path and isolated synthetic demo with migration, seed, and persistent data. |
| CI | Reproducible build/test/smoke and mock infrastructure evidence tied to revision. |
| Staging design | Terraform describes ALB, Fargate services, RDS and ECR. Cloud provisioning, protected runtime identities, physical MFA, real email, restore and capacity evidence require a separately approved environment. |
| Production | No application deployment is claimed. Release gates and documentation describe prerequisites. |

See [Docker demo](../demo/README.md), [Compose file](../demo/compose.yaml), [release preflight](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510181243), and [AWS design](aws-operations.md).

## 14. Performance and scalability

The verification report recorded **559.33 to 371.11 kB**, a 33.7% reduction in the initial raw entry chunk for its cited comparison. Lazy role routes reduce the initial download, while bounded staff and branch pages cut the assignment-control upper bound from **10,000 to 400** and kept later records reachable. These figures measure bundle size and control counts. They do not measure browser time-to-interactive.

The retained discovery investigation reduced the representative first-page six-request iteration from **15 to 9 SQL statements** by combining page and count work and batching effective menu reads. An empty nonzero page still needs a fallback count. The experiments found redundant query work in that fixture, so increasing connection limits or adding an index was unnecessary at that point. The later acceptance sample made **400 reads at 15.82 requests/s**, with zero unexpected responses and a worst endpoint p95 of **15.49 ms** in a synthetic loopback environment.

| Possible pressure | What to observe before changing the design |
| --- | --- |
| Database pool saturation | Compare pool wait, query time, lock wait and utilization. Remove duplicate work before increasing connections. |
| Deep pagination | Measure ordered scans. Keyset pagination trades cheap sequential navigation for different random-page and total-count behavior. |
| Hot checkout or promotion rows | Measure contention and conflicts. Shorten transactions without changing allocation rules silently. |
| Multiple API instances | Shared PostgreSQL and sessions support exploration of horizontal scaling. Verify pooled connection budget, migrations, readiness, and ingress across replicas. |
| Caching | Cache fingerprinted static assets. Public catalog caching needs a freshness policy. Quotes, personal reads and settlement retain actor checks and authoritative data. |

See [portfolio measurements](portfolio/verification.md), [query optimization evidence](module-22-evidence-driven-performance.md), and [acceptance workload](qa/mvp-acceptance.md#measurements).

## 15. Reliability and maintainability

A lost response after checkout or delivery needs reconciliation using an existing attempt or receipt. A stale version needs refreshed data and explicit action. An unavailable dependency needs a recoverable error state and a bounded retry consistent with the operation. A terminal state is explicit. Historical financial amounts remain intact through recovery.

Rollback and immutable snapshots protect consistency. Scoped status history preserves actors, transitions and reasons. Correlation IDs, Actuator and Micrometer support diagnosis. Logs can reconstruct what happened while excluding credentials and personal records. Cloud alarms, operational response and recovery objectives still need staging verification.

| Failure | Recovery or verification |
| --- | --- |
| Checkout response lost after commit | Retry the same attempt and reconcile with the receipt. |
| Concurrent change to order, branch or cart | Reload authoritative state, confirm revised intent, preserve history. |
| Driver cannot complete delivery | Use the supported recovery workflow and verify cash before voiding. |
| Database restore or migration failure | Verify restore, version compatibility, suppression behavior, and rollback on staging. |
| Data growth or proposed lifecycle cleanup | Measure data shape and preserve finance, legal holds and replay identity while evaluating the approved design. |

Small use-case contracts and revision-specific verification make changes easier to evaluate. Shared database coupling and sensitive, cross-role workflows remain explicit risks to manage. See [deployment readiness](docker-deployment-readiness.md), [AWS operations](aws-operations.md), and [retention design](audit/data-retention-policy.md).

## 16. Engineering decisions and trade-offs

These decision summaries are retrospective analysis informed by repository evidence. Each choice follows from the named problem.

| Decision and context | Selected approach and benefit | Alternatives and consequence |
| --- | --- | --- |
| ADR 01 · Marketplace consistency | A modular monolith allows one transaction for related ordering and financial facts. | Microservices could scale and deploy independently, but require cross-service consistency protocols. |
| ADR 02 · Confirmed price | Recompute and require a matching quote version. Snapshots preserve what was purchased. | Trusting cache loses authority. Long-lived reservations add expiry and cleanup. Reconfirmation is visible to the user. |
| ADR 03 · Concurrent commands | Durable receipts, aggregate locks, versions and constraints address distinct failure modes. | In-memory locks fail across processes. Serializable isolation can simplify some arguments at the cost of transaction retries. |
| ADR 04 · Identity revocation | Same-origin cookie sessions and JDBC revocation fit first-party web workspaces. | Stateless tokens require separate revocation design. JDBC adds persistence and lookup cost. |
| ADR 05 · Cash settlement | Preserve original amount and compute collectible cash through shared financial state. | Treating amount as balance misstates closed orders. Rewriting the amount loses history. |
| ADR 06 · Schema authority | Separate Flyway migration and application DML responsibilities. | Automatic ORM schema changes reduce rollout control. A dedicated migration path needs compatibility planning. |
| ADR 07 · Frontend loading | Lazy workspace routes and bounded UI pages reduce initial download and rendering. | One eager bundle removes chunk navigation failure, while loading seldom-used features early. |
| ADR 08 · Release evidence | Frozen builds, checks, scans, smoke tests and mocked plans verify the candidate before any environment change. | Unchecked publication is faster. Evidence-based gates consume CI time and must be repeated when inputs change. |

See [architecture decisions](portfolio/architecture.md#engineering-decisions), [release review](audit/release-candidate-review.md), and [PR #3](https://github.com/AhmedMagdy-GH/Tayyar/pull/3).

## 17. Operational readiness and project boundaries

The verified MVP is suitable for technical evaluation and a reproducible local demonstration. The repository documents a potential hosted topology. Static GitHub Pages publication contains project documentation, while the full-stack application is verified through Docker and CI.

| Area | Implemented or verified | Remaining staging evidence |
| --- | --- | --- |
| Identity | Role and resource scopes, JDBC sessions, controlled staff invitations, and administrator WebAuthn in the production profile | Physical authenticator and recovery rehearsal at the intended HTTPS origin, plus real invitation email |
| Delivery and finance | Platform-operated cash lifecycle, complete order history, and explicit no-cash recovery | Representative operation at scale and audited support procedures |
| Release infrastructure | Immutable images, restricted-container checks, mocked Terraform plans and release gates | Live runtime identities, DNS/TLS, private database reachability, migration readiness and alarms |
| Recovery and capacity | Transaction rollback, persisted history, and reproducible synthetic tests | Backup restore, rollback drill, representative capacity, reliability targets, and real-device accessibility |
| Historical data | Development prototype for policy versions, holds, bounded eligibility and audit | Separate production policy approval and activation. Permanent checkout replay remains a requirement. |

See the [staging verification checklist](qa/mvp-acceptance.md#staging-verification-checklist) and [deployment readiness](docker-deployment-readiness.md).

## 18. Complete system walkthrough

### Discovery, cart and purchase

1. The customer opens the same-origin app and signs in. Public discovery presents the effective menu for the selected branch. The owned address and its delivery-zone context affect serviceability.
2. The cart retains one branch and records the acknowledged item prices. Switching branches prompts a deliberate replacement decision when the current cart would be replaced.
3. The server calculates current availability, merchandise, fees and promotions. In the fictional demo, 125 EGP in merchandise plus 20 EGP delivery gives 145 EGP. A qualifying 12.50 EGP discount makes the total 132.50 EGP.
4. The customer confirms the server quote using a scoped attempt key. The backend validates the actor and the terms and commits order details, purchased snapshots, initial cash payment, any promotional redemption, consumed cart and the durable receipt.
5. Changed terms require review. An ambiguous committed response is reconciled using the same attempt identity.

### Preparation, dispatch and settlement

6. The restaurant operator accepts, prepares and marks the order ready, with branch scope and version checks at each step.
7. An administrator assigns an eligible available driver. The driver operates on their assignment and confirms pickup. The order moves to out for delivery and cash is still pending.
8. The driver confirms completion after collecting cash. Order, payment, assignment and driver availability close together. A completion receipt supports recovery after an uncertain response.
9. Customer and support views agree on the original paid amount and zero outstanding collection. Eligible early cancellations and rejections void pending cash and preserve history. Failed-delivery recovery is separately scoped and verifies cash status.

### Figure 14 · Fulfillment sequence

```mermaid
sequenceDiagram
    participant R as Restaurant workspace
    participant A as Administrator workspace
    participant D as Driver workspace
    participant S as Order and dispatch services
    participant P as PostgreSQL
    R->>S: Accept, prepare and mark ready
    S->>P: Check branch and versions then advance
    A->>S: Assign available driver
    S->>P: Verify order and assignment eligibility
    D->>S: Confirm pickup for own assignment
    S->>P: Progress order and assignment
    D->>S: Confirm delivery and cash collection
    S->>P: Close order, cash and assignment atomically
    S-->>D: Completion receipt
```

### Figure 15 · Domain data flow

```mermaid
flowchart TB
    CFG["Branch, menu, zone and promotion"] --> Q["Current quote"]
    INPUT["Address and cart selections"] --> Q
    Q --> AUTH["Verified checkout command"]
    AUTH --> HIST[("Purchase snapshots and durable receipt")]
    AUTH --> CASH[("Pending cash record")]
    HIST --> OPS["Restaurant, dispatch and driver actions"]
    OPS --> LOG[("Order, assignment and payment history")]
    OPS --> CASH
    CASH --> VIEW["Collectible balance read model"]
    LOG --> SUPPORT["Customer tracking and admin support"]
    VIEW --> SUPPORT
```

Practice the walkthrough using the [guided Docker demo](../demo/README.md). Read the [sequence diagrams](portfolio/sequences.md) and [acceptance report](qa/mvp-acceptance.md) for independent evidence.

## Glossary

| Term | Meaning in Tayyar |
| --- | --- |
| Aggregate | Related state whose invariants must hold during an operation. |
| Branch scope | The tenant-specific restaurant operations an actor may access. |
| Collectible cash | The amount still eligible to collect under the current order and payment states. |
| Command | An intentional request that may change durable business state. |
| DTO | Data transfer object defining a request or response shape. |
| Idempotency | Treating a matching authorized retry as the same durable business operation. |
| Optimistic version | An expected revision used to detect stale updates. |
| Receipt | A committed record used to show or replay an already completed outcome. |
| Reconciliation | Reloading authoritative state after a conflict or an ambiguous response. |
| Snapshot | Historical purchase data captured at the transaction boundary. |
| Testcontainers | Tooling that runs real disposable services during integration tests. |
| Trust boundary | A point where data or authority crosses between security domains and requires validation. |

## Repository references

- **Source and baseline** [Verified merge tree](https://github.com/AhmedMagdy-GH/Tayyar/tree/131ead22dd10ade19bf9f967f9d3bd6fc8729230) and [MVP acceptance PR](https://github.com/AhmedMagdy-GH/Tayyar/pull/3).
- **Architecture and contracts** [Architecture](portfolio/architecture.md), [ERD](portfolio/data-model.md), [sequences](portfolio/sequences.md), and [acceptance report](qa/mvp-acceptance.md).
- **Run and evaluate** [Docker demo](../demo/README.md), [verification](portfolio/verification.md), [application CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510099737), [demo verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510099630), and [merged release preflight](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510181243).

## Physical relationship catalog

Each application table appears once by migration ownership. Primary keys retain column order. Outbound relationships name the referring columns and the target key, including composite relationships. Chapter 7 illustrates common cardinalities, while the catalog records every declared relationship. Consult the [migration definitions](../backend/src/main/resources/db/migration) for column types, alternate keys, checks, triggers and index predicates.

The migrations define **58 application tables** with **90 declared foreign keys**. The catalog includes primary keys and relationship endpoints. Flyway also manages its own migration-history table.

### Identity, tenancy and catalogue

| Table | Primary key | Outbound foreign keys |
| --- | --- | --- |
| `users` | `id` | — |
| `roles` | `name` | — |
| `user_roles` | `user_id, role_name` | `user_id` → `users(id)`<br>`role_name` → `roles(name)` |
| `spring_session` | `primary_id` | — |
| `spring_session_attributes` | `session_primary_id, attribute_name` | `session_primary_id` → `spring_session(primary_id)` |
| `auth_rate_limits` | `key_hash` | — |
| `restaurant_applications` | `id` | `applicant_id` → `users(id)`<br>`id, current_revision` → `application_submissions(application_id, revision)` |
| `application_submissions` | `application_id, revision` | `application_id` → `restaurant_applications(id)` |
| `restaurants` | `id` | `application_id` → `restaurant_applications(id)` |
| `application_decisions` | `application_id, revision` | `reviewer_id` → `users(id)`<br>`restaurant_id` → `restaurants(id)`<br>`application_id, revision` → `application_submissions(application_id, revision)` |
| `restaurant_memberships` | `restaurant_id, user_id` | `restaurant_id` → `restaurants(id)`<br>`user_id` → `users(id)` |
| `restaurant_status_history` | `id` | `restaurant_id` → `restaurants(id)`<br>`actor_id` → `users(id)` |
| `branches` | `id` | `restaurant_id` → `restaurants(id)` |
| `branch_opening_hours` | `branch_id, weekday` | `branch_id` → `branches(id)` |
| `branch_special_hours` | `branch_id, service_date` | `branch_id` → `branches(id)` |
| `branch_staff_assignments` | `branch_id, user_id` | `assigned_by` → `users(id)`<br>`branch_id, restaurant_id` → `branches(id, restaurant_id)`<br>`restaurant_id, user_id` → `restaurant_memberships(restaurant_id, user_id)` |
| `restaurant_menus` | `id` | `restaurant_id` → `restaurants(id)` |
| `menu_categories` | `id` | `menu_id, restaurant_id` → `restaurant_menus(id, restaurant_id)` |
| `menu_items` | `id` | `category_id, restaurant_id` → `menu_categories(id, restaurant_id)` |
| `branch_menu_item_overrides` | `branch_id, item_id` | `branch_id, restaurant_id` → `branches(id, restaurant_id)`<br>`item_id, restaurant_id` → `menu_items(id, restaurant_id)` |
| `customer_addresses` | `id` | `user_id` → `users(id)`<br>`delivery_zone_id` → `delivery_zones(id)` |
| `cities` | `id` | — |
| `delivery_zones` | `id` | `city_id` → `cities(id)` |
| `branch_delivery_zones` | `id` | `branch_id` → `branches(id)`<br>`delivery_zone_id` → `delivery_zones(id)` |

### Purchase, fulfillment and support

| Table | Primary key | Outbound foreign keys |
| --- | --- | --- |
| `carts` | `id` | `customer_id` → `users(id)`<br>`branch_id, restaurant_id` → `branches(id, restaurant_id)` |
| `cart_items` | `id` | `cart_id, restaurant_id` → `carts(id, restaurant_id)`<br>`menu_item_id, restaurant_id` → `menu_items(id, restaurant_id)` |
| `orders` | `id` | `customer_id` → `users(id)`<br>`restaurant_id` → `restaurants(id)`<br>`branch_id, restaurant_id` → `branches(id, restaurant_id)` |
| `order_items` | `id` | `order_id, restaurant_id` → `orders(id, restaurant_id)`<br>`menu_item_id, restaurant_id` → `menu_items(id, restaurant_id)` |
| `order_address_snapshots` | `order_id` | `order_id` → `orders(id)` |
| `order_status_history` | `id` | `order_id` → `orders(id)`<br>`actor_id` → `users(id)` |
| `payments` | `id` | `order_id, currency, amount` → `orders(id, currency, final_total)` |
| `payment_status_history` | `id` | `payment_id` → `payments(id)`<br>`actor_id` → `users(id)` |
| `checkout_receipts` | `customer_id, idempotency_key` | `customer_id` → `users(id)`<br>`cart_id` → `carts(id)`<br>`order_id` → `orders(id)`<br>`payment_id` → `payments(id)` |
| `driver_profiles` | `user_id` | `user_id` → `users(id)` |
| `delivery_assignments` | `id` | `order_id` → `orders(id)`<br>`driver_id` → `driver_profiles(user_id)`<br>`assigned_by` → `users(id)` |
| `driver_state_history` | `id` | `driver_id` → `driver_profiles(user_id)`<br>`actor_id` → `users(id)` |
| `delivery_assignment_history` | `id` | `assignment_id` → `delivery_assignments(id)`<br>`actor_id` → `users(id)` |
| `reviews` | `id` | `order_id, customer_id, restaurant_id, branch_id` → `orders(id, customer_id, restaurant_id, branch_id)` |
| `favorites` | `customer_id, restaurant_id` | `customer_id` → `users(id)`<br>`restaurant_id` → `restaurants(id)` |
| `promotions` | `id` | `restaurant_id` → `restaurants(id)` |
| `order_promotion_snapshots` | `order_id` | `order_id` → `orders(id)`<br>`promotion_id, restaurant_id` → `promotions(id, restaurant_id)`<br>`order_id, restaurant_id` → `orders(id, restaurant_id)` |
| `promotion_redemptions` | `id` | `promotion_id` → `promotions(id)`<br>`customer_id` → `users(id)`<br>`order_id` → `orders(id)` |
| `notifications` | `id` | `recipient_user_id` → `users(id)` |
| `admin_audit_log` | `id` | `actor_id` → `users(id)` |
| `promotion_redemption_restorations` | `redemption_id` | `redemption_id` → `promotion_redemptions(id)` |

### Invitation and administrator security

| Table | Primary key | Outbound foreign keys |
| --- | --- | --- |
| `staff_invitations` | `id` | `restaurant_id` → `restaurants(id)`<br>`invited_by` → `users(id)`<br>`required_membership_user` → `users(id)`<br>`accepted_by` → `users(id)` |
| `staff_invitation_audit` | `id` | `restaurant_id` → `restaurants(id)`<br>`invitation_id` → `staff_invitations(id)`<br>`actor_id` → `users(id)`<br>`affected_user_id` → `users(id)` |
| `user_entities` | `id` | — |
| `user_credentials` | `credential_id` | `user_entity_user_id` → `user_entities(id)` |
| `administrator_mfa_challenges` | `id` | `user_id` → `users(id)` |
| `administrator_mfa_audit` | `id` | `account_id` → `users(id)`<br>`actor_id` → `users(id)` |
| `administrator_mfa_accounts` | `account_id` | `account_id` → `users(id)` |
| `administrator_mfa_grants` | `id` | `account_id` → `users(id)` |
| `administrator_mfa_enrollment_keys` | `grant_id, credential_id` | `grant_id` → `administrator_mfa_grants(id)` |
| `administrator_mfa_recovery_codes` | `account_id, code_hash` | `account_id` → `users(id)` |
| `administrator_mfa_recoveries` | `id` | `account_id` → `users(id)` |
| `administrator_mfa_recovery_approvals` | `recovery_id, responsibility` | `recovery_id` → `administrator_mfa_recoveries(id)`<br>`actor_id` → `users(id)` |
| `administrator_mfa_offline_material` | `account_id` | `account_id` → `users(id)` |

The `verified_restaurant_staff` view derives access readiness from memberships and user verification. The `cash_payment_collectibility` view projects cash state from payments and orders. Notifications and administrator audit use logical references for their varying target types. Checkout retains historical address identity without a live-address foreign key. JDBC session principal identity and WebAuthn account identifiers are also represented according to their own storage contracts.

### Physical schema maps

These panels cover every table in the relationship catalog. Arrows point from a foreign-key table to a referenced table. Repeated parent nodes connect panels. Where two fields refer to the same table, the panel draws one arrow and the catalog lists each field.

### Figure DB-1 · Identity and JDBC sessions

```mermaid
flowchart LR
    t0["users"]
    t1["roles"]
    t2["user roles"]
    t3["spring session"]
    t4["spring session attributes"]
    t5["auth rate limits"]
    t2 --> t1
    t2 --> t0
    t4 --> t3
```

### Figure DB-2 · Restaurant applications and membership

```mermaid
flowchart LR
    t0["restaurant applications"]
    t1["application submissions"]
    t2["restaurants"]
    t3["application decisions"]
    t4["restaurant memberships"]
    t5["restaurant status history"]
    t6["users"]
    t0 --> t1
    t0 --> t6
    t1 --> t0
    t2 --> t0
    t3 --> t1
    t3 --> t2
    t3 --> t6
    t4 --> t2
    t4 --> t6
    t5 --> t2
    t5 --> t6
```

### Figure DB-3 · Branch operations and schedules

```mermaid
flowchart LR
    t0["branches"]
    t1["branch opening hours"]
    t2["branch special hours"]
    t3["branch staff assignments"]
    t4["restaurant memberships"]
    t5["restaurants"]
    t6["users"]
    t0 --> t5
    t1 --> t0
    t2 --> t0
    t3 --> t0
    t3 --> t4
    t3 --> t6
```

### Figure DB-4 · Catalog and branch overrides

```mermaid
flowchart LR
    t0["restaurant menus"]
    t1["menu categories"]
    t2["menu items"]
    t3["branch menu item overrides"]
    t4["branches"]
    t5["restaurants"]
    t0 --> t5
    t1 --> t0
    t2 --> t1
    t3 --> t4
    t3 --> t2
```

### Figure DB-5 · Geography, saved addresses and cart

```mermaid
flowchart LR
    t0["cities"]
    t1["delivery zones"]
    t2["customer addresses"]
    t3["branch delivery zones"]
    t4["carts"]
    t5["cart items"]
    t6["branches"]
    t7["menu items"]
    t8["users"]
    t1 --> t0
    t2 --> t1
    t2 --> t8
    t3 --> t6
    t3 --> t1
    t4 --> t6
    t4 --> t8
    t5 --> t4
    t5 --> t7
```

### Figure DB-6 · Order, payment and checkout records

```mermaid
flowchart LR
    t0["orders"]
    t1["order items"]
    t2["order address snapshots"]
    t3["order status history"]
    t4["payments"]
    t5["payment status history"]
    t6["checkout receipts"]
    t7["branches"]
    t8["carts"]
    t9["menu items"]
    t10["restaurants"]
    t11["users"]
    t0 --> t7
    t0 --> t10
    t0 --> t11
    t1 --> t9
    t1 --> t0
    t2 --> t0
    t3 --> t0
    t3 --> t11
    t4 --> t0
    t5 --> t4
    t5 --> t11
    t6 --> t8
    t6 --> t0
    t6 --> t4
    t6 --> t11
```

### Figure DB-7 · Drivers and fulfillment

```mermaid
flowchart LR
    t0["driver profiles"]
    t1["delivery assignments"]
    t2["driver state history"]
    t3["delivery assignment history"]
    t4["orders"]
    t5["users"]
    t0 --> t5
    t1 --> t0
    t1 --> t4
    t1 --> t5
    t2 --> t0
    t2 --> t5
    t3 --> t1
    t3 --> t5
```

### Figure DB-8 · Engagement and promotions

```mermaid
flowchart LR
    t0["reviews"]
    t1["favorites"]
    t2["notifications"]
    t3["promotions"]
    t4["order promotion snapshots"]
    t5["promotion redemptions"]
    t6["promotion redemption restorations"]
    t7["admin audit log"]
    t8["orders"]
    t9["restaurants"]
    t10["users"]
    t0 --> t8
    t1 --> t9
    t1 --> t10
    t2 --> t10
    t3 --> t9
    t4 --> t8
    t4 --> t3
    t5 --> t8
    t5 --> t3
    t5 --> t10
    t6 --> t5
    t7 --> t10
```

### Figure DB-9 · Staff invitations and credential storage

```mermaid
flowchart LR
    t0["staff invitations"]
    t1["staff invitation audit"]
    t2["user entities"]
    t3["user credentials"]
    t4["restaurants"]
    t5["users"]
    t0 --> t4
    t0 --> t5
    t1 --> t4
    t1 --> t0
    t1 --> t5
    t3 --> t2
```

### Figure DB-10 · Administrator access and recovery

```mermaid
flowchart LR
    t0["MFA challenges"]
    t1["MFA audit"]
    t2["MFA accounts"]
    t3["MFA grants"]
    t4["MFA enrollment keys"]
    t5["MFA recovery codes"]
    t6["MFA recoveries"]
    t7["MFA recovery approvals"]
    t8["MFA offline material"]
    t9["users"]
    t0 --> t9
    t1 --> t9
    t2 --> t9
    t3 --> t9
    t4 --> t3
    t5 --> t9
    t6 --> t9
    t7 --> t6
    t7 --> t9
    t8 --> t9
```
