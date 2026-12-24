# Tayyar

**A food-delivery marketplace that takes a cash order from discovery to settlement.**

Tayyar connects customers, restaurant teams, drivers, and platform administrators. Its Spring Boot modular monolith and React interface share one PostgreSQL model for pricing, order progress, dispatch, and collectible cash.

**[Read the Engineering Handbook (PDF)](docs/Tayyar-Software-Engineering-Handbook.pdf)** · [Run the Docker demo](#run-the-demo) · [Explore the architecture](#system-architecture) · [Browse the documentation](https://ahmedmagdy-gh.github.io/Tayyar/)

[![Application CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/ci.yml)
[![Docker demo verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/portfolio-demo.yml/badge.svg?branch=main)](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/portfolio-demo.yml)
[![Container verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/container-verification.yml/badge.svg?branch=main)](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/container-verification.yml)
[![Java 21](https://img.shields.io/badge/Java-21-B45309)](backend/pom.xml)
[![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-166534)](backend/pom.xml)
[![React 19 and TypeScript](https://img.shields.io/badge/React_19-TypeScript-1D4ED8)](frontend/package.json)
[![PostgreSQL 18](https://img.shields.io/badge/PostgreSQL-18-1E3A8A)](demo/compose.yaml)

[![Tayyar cover showing the customer workspace and its synthetic restaurant catalogue](docs/portfolio/assets/tayyar-cover.webp)](docs/portfolio/screenshots/customer.png)

## Four connected workspaces

![Tayyar workspace previews showing customer discovery, the restaurant order queue, the driver's delivery controls, and administrator order support](docs/portfolio/assets/workspace-gallery.webp)

| Workspace screenshot | What you can do |
| --- | --- |
| **[Customer](docs/portfolio/screenshots/customer.png)** | Discover menus and branches, confirm a cash quote, place or cancel eligible orders, track progress, save favorites, and review completed purchases. |
| **[Restaurant](docs/portfolio/screenshots/restaurant.png)** | Manage the catalogue, branch prices, schedules, and staff access. Operators work the order queue within their granted branch scope. |
| **[Driver](docs/portfolio/screenshots/driver.png)** | Set availability, open an assigned delivery, confirm pickup, record cash collection, and view a completion receipt. |
| **[Administrator](docs/portfolio/screenshots/administrator.png)** | Review restaurant applications, manage operational access, assign drivers, and resolve eligible order or delivery exceptions. |

All screenshots use synthetic data. See a [delivered order and cash receipt](docs/portfolio/screenshots/customer-order.png).

## System architecture

![Tayyar architecture. Four workspaces use a React client, which sends same-origin HTTP through NGINX to the Spring Boot REST API. The backend uses JDBC and JPA against PostgreSQL. Flyway applies migrations with a separate role.](docs/portfolio/assets/system-architecture.svg)

<details>
<summary>Mermaid source for the architecture overview</summary>

```mermaid
flowchart TB
    U["Four actor workspaces"] --> W["React and TypeScript"]
    W -->|"Same-origin HTTP"| G["Demo NGINX gateway"]
    G -->|"REST API"| A["Spring Boot modular monolith"]
    A -->|"JDBC and JPA"| D[("PostgreSQL")]
    F["Flyway migration task"] --> D
```

</details>

| Layer | Stack |
| --- | --- |
| Frontend | React, TypeScript, Vite, React Router, TanStack Query, React Hook Form, Zod |
| Backend | Java 21, Spring Boot, Spring Security, Spring Session JDBC, JDBC, Spring Data JPA |
| Data | PostgreSQL 18, Flyway, versioned aggregates, immutable purchase snapshots |
| Build and verification | Maven, pnpm, Vitest, Testing Library, Testcontainers, Docker Compose, GitHub Actions, Trivy |
| Runtime security | Separate PostgreSQL migration and runtime roles, non-root application images, dependency audit and four image scans |

[Architecture and decisions](docs/portfolio/architecture.md) · [Data model](docs/portfolio/data-model.md) · [Sequence diagrams](docs/portfolio/sequences.md)

## Engineering highlights

- **Authoritative checkout.** The customer confirms a server quote. One transaction records the order, snapshots, pending cash, consumed cart, and permanent replay receipt.
- **Auditable cash settlement.** Payment history preserves the original amount. Collectible cash reflects the current order and payment state. Eligible pre-dispatch closures void pending cash without erasing history.
- **Scoped access and recovery.** Server checks enforce branch, customer, and driver boundaries. Privileged actions require explicit state transitions, with production-profile administrator WebAuthn and protected recovery workflows.
- **Measured improvements.** The initial raw JavaScript entry decreased from 559.33 to 371.11 kB. Bounded staff and branch controls reduced the tested upper bound from 10,000 to 400. [Measurement details](docs/portfolio/verification.md)

## Verified results

| Verification | Result |
| --- | --- |
| [Application CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51542559368) | 154 frontend tests and 330 backend tests, including 261 PostgreSQL Testcontainers tests. Frontend lint, type checking, and production build passed. |
| [Docker demo](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51553247978) | 41 HTTP assertions, four authenticated workspaces, 25 successful migrations, and repeat-safe synthetic seeding. |
| [Container security](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51542559686) | Zero HIGH or CRITICAL findings in the frontend and backend runtime and builder images at the recorded revision. The lockfile scan and restricted-runtime smoke checks also passed. |
| [Browser acceptance](docs/qa/mvp-acceptance.md) | 780 route and viewport checks passed on the recorded candidate across Chrome, Edge, and Firefox. Targeted checks verified the final queue change. |

The evidence above is tied to recorded revisions. Application CI, the Docker demo, and [container verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/container-verification.yml) are the active checks. GitHub Pages serves static documentation, and the application runs locally with synthetic data. The former AWS deployment design remains in Git history.

## Run the demo

Use Git, Docker with Linux containers, Compose v2, and BuildKit.

```sh
git clone https://github.com/AhmedMagdy-GH/Tayyar.git
cd Tayyar
docker compose -f demo/compose.yaml up --build --wait
```

Open **[localhost:18081](http://127.0.0.1:18081/)**. The stack starts an isolated PostgreSQL database, applies migrations, loads synthetic data, and serves the app through a loopback-only gateway. Use the [guided demo](demo/README.md) for the four fictional accounts, the workflow, and troubleshooting. Separate browser profiles let you keep all four roles signed in.

```powershell
pwsh -NoProfile -File ./demo/verify.ps1
```

The optional PowerShell 7 smoke places and completes a synthetic cash order. Stop the demo with `docker compose -f demo/compose.yaml down` and keep its named data volume. For application development, see the [repository and developer guide](docs/README.md), [frontend guide](frontend/README.md), [Docker development guide](docs/docker-deployment-readiness.md), and [environment example](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.env.example).

## Documentation

| Start here | References |
| --- | --- |
| Understand the system | **[Engineering Handbook (PDF)](docs/Tayyar-Software-Engineering-Handbook.pdf)** · [Markdown handbook](docs/Tayyar-Software-Engineering-Handbook.md) · [Cheat sheet](docs/Tayyar-Engineering-Cheat-Sheet.md) |
| Evaluate the MVP | [Acceptance report](docs/qa/mvp-acceptance.md) · [Engineering evidence](docs/portfolio/verification.md) · [Demo verification workflow](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.github/workflows/portfolio-demo.yml) |
| Study the critical workflows | [Checkout](docs/checkout.md) · [Order lifecycle](docs/order-lifecycle.md) · [Driver operations](docs/driver-operations.md) · [Identity and access](docs/identity.md) |
| Present the project | [Case study](docs/portfolio/case-study.md) · [Interview guide](docs/portfolio/interview-guide.md) · [Demo script](docs/portfolio/video-script.md) · [Technical presentation](docs/portfolio/presentation-outline.md) |
