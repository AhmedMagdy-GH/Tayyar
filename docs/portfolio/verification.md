# Verified engineering results

The engineering milestone was merged through [pull request #1](https://github.com/AhmedMagdy-GH/Tayyar/pull/1). The verified merge commit on main is [77e7b630fbce7be064efa0bfce29052376974a1f](https://github.com/AhmedMagdy-GH/Tayyar/commit/77e7b630fbce7be064efa0bfce29052376974a1f). The approved PR head was 1191a70930f0138c4e5097f4907aafbf782c699f, with identical application tree 3f31ae078211e1b30043cd1ded321e1cb7419441.

## Test and release evidence

| Gate | Verified result |
| --- | --- |
| Backend unit and controller tests | 69 passed |
| PostgreSQL 18 Docker-backed Testcontainers integration tests | 261 passed across 22 classes, zero failures/errors/skips |
| Frontend Vitest | 153 passed across 25 files |
| k6 summary exporter | 2 passed |
| Frontend quality | ESLint, TypeScript and locked production build passed |
| Database | All 25 Flyway migrations, fresh schema and tested upgrade paths |
| Release preflight | Both runtime images built and exercised; non-root, health and filesystem restrictions verified |
| Container security | Maven builder, Java runtime, frontend builder and NGINX runtime: zero HIGH/CRITICAL findings in the final PR preflight |
| Post-merge container checks | Both runtime images rescanned with zero HIGH/CRITICAL findings |
| Dependency and infrastructure gates | Registry vulnerability audit passed with zero findings; Terraform format, validation and three mocked plans passed |

The 261 integration methods include 31 checkout regression tests and seven retention design tests. These are subsets of the total. The four-image result is a point-in-time scan of the approved candidate. Advisory databases and external repositories evolve.

- [Successful GitHub Actions CI on merged main](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50546387516)
- [Successful manual non-deploying preflight on merged main](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50546471939)
- [All four final image scans at the approved PR revision](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/50223830890)
- [Local release-candidate report and engineering measurements](../audit/release-candidate-review.md)

## Security design and verification

| Control | Mechanism verified in application tests or release checks |
| --- | --- |
| Identity and browser sessions | BCrypt password hashing, JDBC session ID rotation at login, HttpOnly cookies, production Secure/SameSite policy, CSRF rotation, idle and absolute expiry |
| Least privilege | Role authorization, owner/staff branch scopes, resource ownership, security-version revocation and restricted database runtime role |
| Staff lifecycle | Explicit verified-email invitation acceptance, hashed expiring token, scoped grants and verification-epoch revocation |
| Administrator authentication | Production WebAuthn user verification, distinct credential keys on enrollment, governed recovery proofs and independent approvals |
| Input and financial integrity | Typed request contracts, authoritative server quote, exact decimal calculations, state guards and DB constraints |
| Payment and audit | Atomic cash delivery and voiding, append-only histories, central cash collectibility view preserving historical amounts |
| Abuse protection | PostgreSQL-backed rate limits, separate checkout replay/new-purchase admission, trusted-ingress configuration |
| Supply chain and runtime | Digest-pinned base images, verified native pnpm installation, frozen lockfile, non-root runtime images, read-only root filesystems, dropped capabilities and scanner gate |
| Secrets | Current candidate and load-test exports scanned clean; previous synthetic benchmark session material was triaged during integration and is no longer present in the tracked snapshot |

See [identity](../identity.md), [administrator MFA](../administrator-mfa.md), [trusted ingress](../trusted-ingress.md) and [production hardening](../production-hardening.md).

## Measured performance improvements

| Measure | Before | After | Change |
| --- | ---: | ---: | ---: |
| Initial JavaScript entry (minified Vite output) | 559.33 kB | 371.11 kB | 33.7% smaller |
| Initial JavaScript entry (gzip) | 170.45 kB | 115.32 kB | 32.3% smaller |
| Maximum rendered staff/branch assignment controls | 10,000 potential (100 × 100) | 400 (20 × 20) | 96% lower upper bound |
| Staff/branch record 101 | Inaccessible from first-page UI | Navigable in regression | Correct large-tenant access |

The bundle comparison used the same locked dependencies at the local engineering phase. Lazy-route loading shifts some transfer to navigation. The assignment matrix measures rendered control count. Earlier discovery measurement used 320 restaurants and 540 branches and produced a 1.305 ms PostgreSQL server execution time for one sampled warm-cache deep page. These are local size and query-plan measurements. Production latency, throughput and capacity require representative load, cache, contention and pool measurements. Nested staff context/grant response growth remains a scaling consideration.

## Portfolio-specific demonstration

On a new disposable PostgreSQL 18.6 database, the portfolio role setup, all 25 migrations and sample seed completed. Running the seed a second time preserved the original fixture. The packaged backend and actual locked frontend were used.

- The automated smoke passed 41 HTTP assertions spanning all four identities, authorization denials, confirmed quote, permanent receipt replay, consumed-cart rejection, stale-order rejection, driver assignment, delivery, cash collection and engagement. The initial portfolio report undercounted the existing assertions as 36. The native and hosted smoke logs both contain 41.
- The resulting cash order was 145 EGP, delivered and paid, with collectible cash reduced to zero.
- A separate authenticated Chromium session captured real customer, restaurant, administrator, mobile driver and delivered-order screens using another synthetic order.

The portfolio documentation's relative file links and smoke-script syntax were checked, and the two local portfolio commits passed a scoped, redacted Gitleaks scan with zero findings.

The portfolio Compose definition is separate from the engineering milestone. During initial preparation, Docker Compose v5.8.1 accepted `docker compose -f demo/compose.yaml config --quiet`. Docker Desktop's Linux engine was unavailable, so the initial demo smoke used native PostgreSQL, the packaged backend, compiled frontend and a loopback same-origin gateway. The underlying application's runtime container gate passed in hosted CI.

The dedicated [Portfolio demo verification workflow](../../.github/workflows/portfolio-demo.yml) exercises the complete Compose stack on a GitHub-hosted Linux runner, including clean migrations, seed preservation before and after a delivered order, loopback publication, non-root/read-only application containers, all HTTP smoke assertions and four authenticated browser views. It also verifies relative links, heading anchors, Mermaid rendering and screenshot decoding. The [workflow runs](https://github.com/AhmedMagdy-GH/Tayyar/actions/workflows/portfolio-demo.yml) provide revision-specific results.

## Production evidence boundary

The application, checked-in Terraform design and mocked plan tests are implemented. Live AWS account/region, ALB HTTPS, ECS/RDS connectivity, actual role grants, protected GitHub environments, OIDC, provider email delivery, genuine independent authenticators, database recovery, rollback, service budgets and real-user accessibility/performance remain staging prerequisites. No AWS deployment or commercial production operations are claimed. Production data-retention periods require legal, privacy and financial review and separate approval. The retention prototype has execution disabled and checkout replay remains permanent.
