# Tayyar — technical case study

**Project:** A full-stack food-delivery marketplace for customers, restaurant operations, delivery drivers and platform administrators.

**Technology:** Java 21, Spring Boot, PostgreSQL, Flyway, React, TypeScript, Docker, Testcontainers and GitHub Actions.

## Engineering problem

An order crosses several independent actors, and each actor can retry, act on stale state or race another request. A customer must receive the original receipt after a lost response, a restaurant must operate within its tenant scope, and a failed delivery must preserve an accurate financial record. These requirements drive the data and transaction design.

## Design and implementation

- Organized a modular monolith around identity, restaurants, branches, menu, checkout, order, payment and dispatch. Used narrow cross-module contracts and a shared PostgreSQL transaction boundary.
- Implemented server-authoritative quotes, single-branch carts, promotion eligibility and permanent checkout idempotency using immutable receipts, row locking and unique constraints.
- Modeled cash payment and delivery as explicit state transitions with append-only histories. Successful delivery atomically completes order, payment, assignment and driver availability. Rejected/cancelled orders preserve original amounts and audited voids.
- Delivered four role-specific React workspaces, scoped tenant authorization, JDBC sessions, CSRF, verified staff invitations and production administrator WebAuthn.
- Reduced initial JavaScript size through route-level lazy loading and bounded large-tenant assignment rendering through independent pagination.
- Established digest-pinned Docker builds, reproducible dependency installation, PostgreSQL Testcontainers regression tests and security-gated release CI.

## Verified outcome

| Evidence | Result |
| --- | --- |
| Backend | 69 unit/controller + 261 PostgreSQL integration tests passed |
| Frontend | 153 tests passed; lint, type checking and build passed |
| Container security | 0 HIGH/CRITICAL findings across both runtime and both builder images at approved PR revision |
| Initial JavaScript entry | 559.33 → 371.11 kB (−33.7%) |
| Initial gzip entry | 170.45 → 115.32 kB (−32.3%) |
| Staff assignment controls | Upper bound 10,000 → 400 (−96%) |

The milestone was merged and verified through [PR #1](https://github.com/AhmedMagdy-GH/Tayyar/pull/1). [Merged CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50546387516) and [release preflight](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50546471939) passed. [Detailed evidence](verification.md), [architecture](architecture.md) and [demo](../../demo/README.md) are included in the repository.

## CV-ready bullets

- Developed Tayyar, a four-role food-delivery marketplace using Java 21, Spring Boot, PostgreSQL, React and TypeScript, with transactional cash settlement, scoped authorization and durable checkout idempotency.
- Reduced initial JavaScript bundle size by 33.7% and bounded large-tenant staff assignment rendering by 96% through route lazy loading and pagination.
- Verified 330 backend and 153 frontend tests, including Docker-backed PostgreSQL integration tests, and achieved zero HIGH/CRITICAL findings across four application build/runtime images at the approved revision.

Use bullets that reflect your personal contribution and ownership. The project demonstrates verified application engineering and release automation. Live commercial deployment, paid traffic, production capacity and AWS operational validation remain unverified.
