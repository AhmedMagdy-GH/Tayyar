# Repository coverage

**Baseline** 502 tracked paths at 691c39985d4a8aad597256092204764ac794e04a. The [repository CSV](repository-coverage.csv) records every Git-tracked path, physical line count, inspection depth and evidence pointer. Paths in build output, node_modules, Maven cache and generated reports are outside the source scope. Repository and parent AGENTS.md locations were checked.

| Scope | Tracked | Inspection completed |
| --- | ---: | --- |
| Frontend | 135 | Full content of 133 non-empty paths, one empty placeholder and one lockfile assessed through package and advisory inventory. Includes TS/TSX, CSS, tests, Vite, lint and env settings. [Full read log](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/frontend-deep-progress.md) |
| Backend | 290 | Full content of 219 production Java files, 38 Java tests, one test SQL resource, 19 migrations, five runtime settings and six authored build/packaging support files. Two upstream Maven wrapper launchers were assessed at the integration and pinning level. [Java log](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/backend-deep-progress.md) · [QA log](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/backend-test-deep-progress.md) |
| Documentation | 27 | Tracked smoke script and database inspection SQL were read completely. Other paths are marked full, section-screened or empty in the companion documentation ledger. [Documentation ledger and findings](documentation-coverage.md) |
| Load tests | 44 | Eight authored scripts/config files and the README were read. The 35 result JSON files are inventory-only historical outputs. No destructive harness or seed command was executed. [Performance and limitations](database-infrastructure.md) |
| Root, CI and Docker database bootstrap | 6 | README, environment template, ignore rules, Compose, CI and PostgreSQL initialization reviewed. [Deployment review](database-infrastructure.md) |

The CSV classifies 436 authored source and configuration paths as full-file. It records 26 Markdown paths separately to preserve individual documentation depth. Two empty placeholders, one lockfile, two upstream launcher scripts and 35 historical load artifacts account for the rest. Some Markdown paths received full reads, including the root and load-test READMEs, as recorded in this ledger. A full read denotes static inspection, so findings and actual tests are independently labeled.

## Remaining verification

- Upstream Maven wrapper internals, dependency internals and original generated load result contents were outside the full-content pass. Maven wrapper invocation, the artifact hash pin and its integration were checked.
- Older explanatory and historical Markdown sections outside named ranges received heading-level screening. Their archived runs do not establish current behavior.
- Docker/Compose, contact/notification providers beyond the implemented in-app mechanism, actual production ingress and recovery environment, and all production and customer data were outside runtime access.
- Backend Testcontainers methods, image OS advisories, load capacity, and full accessibility, browser and localization coverage remain open. Specific failures and passing native alternatives are recorded in [verification](verification.md).
