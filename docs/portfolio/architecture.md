# System architecture

Tayyar is a transactional food-delivery marketplace designed as a modular monolith. Its React application serves four role-specific workspaces, and its Java backend keeps order, cash and fulfillment invariants inside PostgreSQL transactions. The current application uses Egyptian pound (EGP) pricing and platform-operated cash delivery.

## Runtime topology

```mermaid
flowchart LR
    C[Customer] --> UI
    R[Restaurant owner / staff] --> UI
    D[Assigned driver] --> UI
    A[Administrator] --> UI
    subgraph Browser
        UI["React 19 + TypeScript<br/>React Router · TanStack Query"]
    end
    UI -->|same-origin HTTP / HTTPS| G["Local NGINX gateway<br/>static assets and API proxy"]
    G -->|/api/v1| API["Spring Boot 4.1.3<br/>REST API · Spring Security"]
    API --> APP["Feature services<br/>domain rules · transactions"]
    APP --> DB[("PostgreSQL 18<br/>application data · JDBC sessions")]
    MIG["Flyway V1–V25<br/>separate migration role"] --> DB
    APP -. "production profile" .-> MAIL["Resend adapter"]
```

The [portfolio Compose stack](../../demo/README.md) uses a loopback-only NGINX gateway and isolated database. Normal developer Compose runs the backend and database, with Vite providing the local API proxy. The standalone frontend image serves static assets and returns 404 for `/api/`. The demo supplies its same-origin proxy configuration separately. Local email delivery is simulated. The optional production-profile adapter requires external configuration and is outside the local demo.

## Technology stack

| Layer | Technology and purpose |
| --- | --- |
| Browser | React 19, TypeScript 5.9, Vite 7, React Router 7, Tailwind CSS 4 and feature CSS |
| Client data | TanStack Query, typed transport contracts, React Hook Form and Zod |
| API | Java 21, Spring Boot 4.1.3, Spring MVC, Spring Security, Jakarta Validation |
| Persistence | PostgreSQL 18.6, JDBC read models and stores, Spring Data JPA, HikariCP, Flyway |
| Identity | Spring Session JDBC, BCrypt, CSRF, role and tenant authorization, WebAuthn |
| Verification | Maven 3.10.3, JUnit, Mockito, Testcontainers, Vitest, Testing Library, ESLint, TypeScript |
| Delivery | GitHub Actions, digest-pinned Docker images, pnpm 12.29.0, NGINX, Trivy |
| Observability | Spring Actuator, Micrometer/Prometheus, correlation IDs, structured logs |
| Local packaging | Independent developer and demo Compose stacks, separate PostgreSQL identities, and dedicated container verification |

## Backend module ownership

Packages are organized around domain responsibility. Controllers validate inputs and delegate to services. Services own transaction boundaries and access checks, and repositories or JDBC stores implement persistence. Read models join data for a consumer without transferring ownership of write rules.

| Packages | Responsibility |
| --- | --- |
| `auth`, `auth.mfa`, `user`, `email` | Identity, session security, administrator enrollment/recovery and email abstraction |
| `restaurant`, `branch`, `menu` | Applications, ownership, staff memberships, branch operation, schedules, catalogue and overrides |
| `address`, `delivery.zone`, `discovery` | Owned addresses, configured geography, serviceability and public catalogue queries |
| `cart`, `checkout`, `promotion` | Single-branch cart, authoritative quote, promotion eligibility, durable purchase and replay |
| `order`, `payment`, `delivery.dispatch` | Order/payment lifecycle, driver assignment and atomic delivery or failure recovery |
| `review`, `favorite`, `notification` | Customer engagement and durable in-app notifications |
| `admin`, `readmodel.restaurant`, `operations`, `common`, `health` | Privileged support, scoped read projections, cross-cutting errors, metrics and readiness |

```mermaid
flowchart TB
    HTTP["Controllers / authorization"] --> Services["Feature services"]
    Services --> Store["JDBC stores / JPA repositories"]
    Store --> PG[("PostgreSQL")]
    Services --> Views["Consumer read models"]
    Views --> PG
    Checkout["CheckoutService"] --> Cart["CartCheckout"]
    Checkout --> Promotion["Promotion evaluation / redemption"]
    Checkout --> Order["OrderService"]
    Checkout --> Payment["PaymentService"]
    Dispatch["DeliveryAssignmentService<br/>DriverOrderService / DeliveryRecoveryService"] --> Fulfillment["OrderFulfillment · PaymentFulfillment"]
    Fulfillment --> Order
    Fulfillment --> Payment
    Order --> Notifications["NotificationService"]
    Dispatch --> Notifications
```

The diagram shows selected collaboration boundaries. These are ordinary Java calls within the same process and transaction, and the modules share the database. `CartCheckout`, `OrderFulfillment` and `PaymentFulfillment` restrict the responsibilities that cross feature boundaries. Administrator recovery has its own service and shares narrow identity helpers. Frontend workspaces separate route guards, query state, forms and reusable UI contracts.

## Frontend module ownership

| Directory | Responsibility |
| --- | --- |
| [`app/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/app) | Entry route tree, lazy workspace boundaries, session and route error handling |
| [`pages/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/pages) | Customer discovery, addresses, cart, checkout, order history and account pages |
| [`restaurant/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/restaurant) | Tenant context, shell, order operations, menu and staff management |
| [`driver/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/driver) | Mobile-oriented assigned deliveries, availability and fulfillment actions |
| [`admin/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/admin) | Privileged routing and authentication, support views, user/restaurant/driver operations and audit |
| [`api/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/api) | Typed API contracts, CSRF-aware transport, query keys, session-scoped cache cleanup and per-feature request functions |
| [`components/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/components), [`hooks/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/hooks), [`utils/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/utils), [`styles/`](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/frontend/src/styles) | Shared UI, customer and zone queries, reusable formatting/validation helpers and visual styles |

TanStack Query centralizes server read state and invalidation after mutations; React state tracks transient form and UI interaction. The checkout page preserves the attempt identity across uncertain responses. Route guards provide the appropriate workspace navigation, while each backend action enforces its own permissions.

## Engineering decisions

| Decision | Reason and trade-off |
| --- | --- |
| Modular monolith | A single deployment and database transaction simplify correctness for financial and fulfillment invariants. Feature boundaries leave room to split workloads later if measured operational needs justify it. |
| Server-authoritative quote and immutable receipt | Prices, branch eligibility, promotion usage and saved address are checked by the server. A durable receipt resolves uncertain responses without duplicate orders. Reconfirmation adds an explicit customer step after changes. |
| PostgreSQL row locks, versions and constraints | Locks serialize competing aggregate writes across app instances, and versions detect stale clients. Unique and partial unique indexes, checks and triggers enforce invariants even when writes race. Lock order and transaction scope must be maintained carefully. |
| Typed DTOs and explicit state transitions | The API accepts only the input to a particular action. Domain actions own valid transitions, histories and notifications. Exceptional cases require explicit recovery commands. |
| Session cookies and CSRF | JDBC-backed HttpOnly sessions fit a same-origin browser app. Role checks, tenant membership and security versions restrict or revoke access. Production administrator accounts additionally require WebAuthn and fresh privilege proof. |
| Separate migration and runtime credentials | Flyway controls schema changes, the runtime role handles application DML, and Hibernate validates. Release procedures must account for migration lock budgets and reader/writer compatibility. |
| React lazy routes and bounded pagination | Role workspaces and less-frequent pages load on demand, while page boundaries limit rendered controls. Shared query keys and scoped invalidation recover authoritative state after writes. |
| Pinned, scanned build pipeline | Fixed image and tool digests, frozen pnpm dependencies and script-disabled installation make the build traceable. Separate builder and runtime scans detect toolchain and packaged application risks. |

## Boundaries and future work

- Implemented and verified locally/CI: platform delivery, cash checkout, quote confirmation, the four role workspaces, scoped staff invitation, administrator MFA design and tests, audited and immutable payment/order history, in-app notifications, reviews and favorites.
- Product boundaries: card provider, restaurant-operated fulfillment completion, live GPS tracking, geocoded serviceability, real-time traffic ETA and provider settlement integration remain out of scope.
- Scope boundary: this portfolio operates through local Docker. The former AWS design is historical. Real email, physical authenticators, external capacity and disaster recovery are outside the verified demo. Runtime retention remains disabled. [Current repository guide](../README.md)

See the [ERD](data-model.md), [key sequences](sequences.md), and [verification evidence](verification.md).
