# Tayyar · Food delivery marketplace

Tayyar is a full-stack marketplace connecting customers, restaurant teams, delivery drivers and platform administrators. Its Java/Spring Boot modular monolith and React/TypeScript frontend support a complete cash-on-delivery order lifecycle, with server-authoritative pricing, tenant-scoped authorization, permanent checkout idempotency and auditable financial transitions.

[Architecture](docs/portfolio/architecture.md) · [ERD](docs/portfolio/data-model.md) · [Interaction sequences](docs/portfolio/sequences.md) · [Local demo](demo/README.md) · [Engineering evidence](docs/portfolio/verification.md) · [Case study](docs/portfolio/case-study.md) · [Interview guide](docs/portfolio/interview-guide.md)

## Four connected workspaces

| Workspace | Implemented capabilities |
| --- | --- |
| Customer | Discover restaurants, configure address, choose branch and menu items, confirm a cash quote, place/track/cancel orders, reviews, favorites and notifications |
| Restaurant | Owner and scoped staff access, restaurant onboarding, menu, branch prices and operational schedules, order acceptance and preparation |
| Driver | Availability, assigned deliveries, pickup, cash collection, delivery completion and private completion receipt |
| Administrator | User and restaurant operations, application reviews, delivery assignment and recovery, order support and financial history |

<table>
<tr>
<td width="50%"><strong>Customer catalogue</strong><br><a href="docs/portfolio/screenshots/customer.png"><img src="docs/portfolio/screenshots/customer.png" alt="Customer restaurant catalogue showing sample items and prices"></a></td>
<td width="50%"><strong>Restaurant operations</strong><br><a href="docs/portfolio/screenshots/restaurant.png"><img src="docs/portfolio/screenshots/restaurant.png" alt="Restaurant order acceptance, items and delivery snapshot"></a></td>
</tr>
<tr>
<td><strong>Administrator support</strong><br><a href="docs/portfolio/screenshots/administrator.png"><img src="docs/portfolio/screenshots/administrator.png" alt="Admin order detail and cash collection state"></a></td>
<td align="center"><strong>Mobile driver workspace</strong><br><a href="docs/portfolio/screenshots/driver.png"><img src="docs/portfolio/screenshots/driver.png" width="180" alt="Mobile driver assigned order and cash collection"></a></td>
</tr>
</table>

[View the delivered customer order and paid cash](docs/portfolio/screenshots/customer-order.png). Screenshots were taken in authenticated application workspaces using fictional data.

## Run the portfolio demo

Requires Docker with Linux containers, Compose v2 and BuildKit. Clone the repository, enter its root, then run:

```sh
docker compose -f demo/compose.yaml up --build --wait
```

Open <http://127.0.0.1:18081/>. The isolated stack starts a separate PostgreSQL database, applies Flyway migrations, loads the fictional fixture, starts the backend and serves the frontend through a loopback-only gateway.

Four preconfigured demo accounts are documented in the [guided demonstration](demo/README.md), along with the eight-minute scenario, expected pricing, automated smoke and troubleshooting. Local demo credentials are intentionally fictional. Production requires separate secret management and administrator passkey enforcement.

```powershell
pwsh -NoProfile -File ./demo/verify.ps1
```

The optional PowerShell 7 smoke verifies all four roles and completes a synthetic cash order. Stop the stack while preserving its demo data with `docker compose -f demo/compose.yaml down`.

## Architecture and stack

```mermaid
flowchart LR
    U["Four role workspaces"] --> F["React · TypeScript"]
    F -->|REST / same-origin| B["Spring Boot · Java 21"]
    B --> S["Domain services and transaction boundaries"]
    S --> P[("PostgreSQL 18")]
    M["Flyway V1–V25"] --> P
```

| Layer | Stack |
| --- | --- |
| Frontend | React 19, TypeScript, Vite, React Router, TanStack Query, Tailwind CSS |
| Backend | Java 21, Spring Boot 4.1.3, Spring Security, JDBC, Spring Data JPA |
| Data and identity | PostgreSQL 18, Flyway, Spring Session JDBC, BCrypt, CSRF, WebAuthn |
| Testing and delivery | Maven, Testcontainers, Vitest, Testing Library, pnpm, Docker, GitHub Actions, Trivy |
| Infrastructure design | Terraform, AWS ALB/ECS Fargate/RDS/ECR, release and staging evidence gates |

Key decisions:

- Modular monolith with domain-owned services and narrow cross-feature contracts, enabling one database transaction for each financial or dispatch operation.
- Durable checkout receipts, immutable order snapshots, exact decimal amounts and server-authoritative quote confirmation.
- Version checks, transaction locks, unique constraints and explicit order, payment and assignment state machines.
- Scoped restaurant staff grants, customer/driver ownership checks, session revocation and production administrator WebAuthn.
- Lazy frontend routes, bounded staff/branch pagination, separate migration credentials and verified container supply chain.

See the [architecture and engineering decisions](docs/portfolio/architecture.md) for module boundaries and trade-offs, the [ERD](docs/portfolio/data-model.md) for physical relationships and [key sequences](docs/portfolio/sequences.md) for checkout, delivery and staff invitations.

## Verified engineering milestone

The application revision merged through [PR #1](https://github.com/AhmedMagdy-GH/Tayyar/pull/1) passed [post-merge CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50546387516) and [non-deploying container preflight](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50546471939).

| Metric | Verified result |
| --- | --- |
| Backend tests | 69 unit/controller + 261 PostgreSQL Testcontainers integration passed |
| Frontend tests | 153 passed, with lint, type checking and production build |
| Database migrations | 25 Flyway migrations |
| Container vulnerabilities | 0 HIGH/CRITICAL across four builder/runtime images in final PR preflight |
| Initial JavaScript | 559.33 → 371.11 kB minified (33.7% reduction) |
| Initial gzip JavaScript | 170.45 → 115.32 kB (32.3% reduction) |
| Staff/branch rendered controls | 10,000 → 400 upper bound (96% reduction) |

The scan result is tied to the approved revision and scan time. The portfolio smoke separately passed 36 HTTP assertions against an isolated native PostgreSQL backend and the actual frontend was exercised in Chromium. The new demo Compose stack awaits an end-to-end Docker-engine execution.

[Verification evidence](docs/portfolio/verification.md) includes test counts, CI run links, security controls, measurement caveats and production prerequisites.

## Developer setup and tests

The normal development stack is independent from the portfolio demo.

```sh
docker compose up --build --wait
```

The root Compose applies migrations once and starts PostgreSQL and the backend at port 8080. Use Node.js 24 and pinned pnpm 12.29.0 for the Vite client.

```sh
cd frontend
pnpm install --frozen-lockfile --ignore-scripts
pnpm run dev
```

Open <http://localhost:5173/>. Vite proxies API requests to the backend. See the [frontend setup guide](frontend/README.md). The backend compatibility health endpoint is <http://localhost:8080/api/v1/health> and Actuator exposes liveness and readiness probes.

With Java 21 and the Maven wrapper, run from the backend directory:

```powershell
.\mvnw.cmd test
.\mvnw.cmd verify
```

On Linux/macOS use `./mvnw`. The verify gate adds real PostgreSQL integration containers and packaging; a running Docker engine is required. From `frontend/` run:

```sh
pnpm run lint
pnpm test
pnpm run build
```

The build includes TypeScript checking. For standalone backend configuration, migrations and safe database roles, see [.env.example](.env.example), [identity](docs/identity.md), [Docker and deployment readiness](docs/docker-deployment-readiness.md) and the [read-only database inspection](docs/database-inspection.sql). Flyway is the sole schema writer, Hibernate validates the schema and the runtime database identity requires no DDL rights.

## Documentation

| Topic | Reference |
| --- | --- |
| Onboarding and catalogue | [Restaurants](docs/restaurants.md), [branches](docs/branches.md), [menu](docs/menu.md), [discovery](docs/discovery.md) |
| Ordering | [Addresses](docs/addresses.md), [zones](docs/delivery-zones.md), [cart](docs/cart.md), [checkout](docs/checkout.md), [promotions](docs/module-15-promotions.md) |
| Operations | [Order lifecycle](docs/order-lifecycle.md), [order operations](docs/order-operations.md), [driver operations](docs/driver-operations.md), [administrator operations](docs/module-17-platform-admin-operations.md) |
| Security | [Identity](docs/identity.md), [staff invitations](docs/staff-invitations.md), [administrator MFA](docs/administrator-mfa.md), [production hardening](docs/production-hardening.md) |
| Verification and presentation | [Release-candidate review](docs/audit/release-candidate-review.md), [case study](docs/portfolio/case-study.md), [technical interview guide](docs/portfolio/interview-guide.md) |

## Delivery boundary

Cash checkout and Tayyar-operated delivery are implemented. Integration with card providers, restaurant-operated fulfillment completion, live GPS, geocoded routing and traffic-based ETA remain outside the current product boundary.

AWS infrastructure definitions and release automation are checked in and tested through mocked plans and CI preflight. Actual commercial production deployment, cloud configuration, protected environments, physical authenticator/email verification, restore and rollback exercises and representative load targets await staging evidence. The approved development retention prototype remains disabled for runtime deletion, archival and redaction; permanent checkout replay is preserved.
