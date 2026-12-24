# Docker development and verification

Tayyar has two local Compose entry points. Both use PostgreSQL 18, the same backend Dockerfile, separate application and migration roles, and a finite Flyway migration job. Choose the stack that matches your task.

| Stack | Start command | Purpose |
| --- | --- | --- |
| Developer | `docker compose up --build --wait` | PostgreSQL and a loopback API at port 8080. Run Vite separately for frontend edits. This stack does not seed sample business data. |
| Demo | `docker compose -f demo/compose.yaml up --build --wait` | Packaged frontend and API through one loopback gateway at port 18081, with fictional data and four ready-to-use workspaces. |

Prerequisites are Docker with Linux containers, Compose v2, BuildKit and access to public build dependencies. Docker builds use their own Java, Maven, Node and pnpm toolchains. For frontend source development, use the [frontend guide](../frontend/README.md). The [guided demo](../demo/README.md) includes fictional accounts, a full workflow and the optional HTTP smoke.

## Startup, storage and credentials

PostgreSQL creates roles and a database on first initialization of an empty volume. The migration identity owns schema changes and Flyway history. The runtime identity has the database and schema privileges needed for application DML and does not create or drop schema objects. The finite migration service applies all 25 versioned migrations before the backend becomes ready. The demo adds a finite, repeat-safe seed service. PostgreSQL has no external host port in either stack.

The developer stack uses the local defaults in root Compose. Use an ignored `.env` for optional overrides based on the [environment example](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.env.example). PostgreSQL receives its superuser credential. Only the database initialization and migration service receive migration credentials. The running backend uses the restricted runtime identity. Changing environment values does not reinitialize an existing database or rewrite its roles.

Both stacks keep PostgreSQL data in named project volumes. Use `docker compose stop` for the developer stack or `docker compose -f demo/compose.yaml stop` for the demo. Inspect an existing volume and its logs before changing database settings. Use a new isolated project for a clean verification exercise so existing data remains intact.

## Container protections

The backend build uses the digest-pinned Maven 3.10.3 and Java 21 builder and the pinned Eclipse Temurin JRE. The runtime image contains the JAR and its compiled Java readiness probe. It runs as UID/GID 10001. The frontend uses a pinned Node 24 Alpine builder with a verified pnpm binary and a non-root NGINX runtime. The demo supplies its NGINX gateway configuration so browser requests and API calls are same-origin.

Both Compose stacks make application root filesystems read-only, drop Linux capabilities and grant bounded temporary space. The developer API and demo gateway publish loopback ports. The security profile and its tests remain in the application. The Compose entry points explicitly select the local profile instead of requiring production cookie, passkey or external mail configuration.

## Troubleshooting

- **Check startup order.** Run `docker compose ps --all` and `docker compose logs postgres migrate backend` with the appropriate Compose file. The finite migration and demo seed jobs should exit successfully.
- **Check readiness.** Use `curl --fail http://127.0.0.1:8080/actuator/health/readiness` for the developer API and `curl --fail http://127.0.0.1:18081/healthz` for the demo gateway. Liveness excludes database status. Readiness includes database access.
- **Check a port conflict.** Override `BACKEND_HOST_PORT` for the developer stack. The tutorial and smoke use the demo gateway's documented loopback port, so keep that port free for demo verification.
- **Check persisted schema.** Run the example queries in [database inspection](database-inspection.sql) with an explicitly scoped local account and inspect successful Flyway histories. Existing PostgreSQL volumes outlive backend restarts.

## Verification

Application CI runs the frontend and backend suites, including PostgreSQL Testcontainers. The demo workflow checks 25 migrations, seed repeatability, image restrictions, the 41 HTTP assertions and four authenticated browser workspaces. Container verification audits the lockfile and scans the frontend and backend builders and runtimes at HIGH/CRITICAL for pull requests. It verifies both runtime containers, including a real database migration and restricted non-root readiness.

See the [repository guide](README.md#verification) for workflow entry points and [engineering evidence](portfolio/verification.md) for the recorded results. The retired deployment design is a historical Git artifact.
