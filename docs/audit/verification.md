# Verification at revision 691c399

The audit used only synthetic fixtures on a dedicated loopback stack. Application code and tracked tests stayed byte-for-byte unchanged. Existing captured command outputs and the explanatory records below distinguish test failures from fixture startup failures.

| Check | Command and result |
| --- | --- |
| Frontend lint, tests and build | From frontend, npm run lint, npm run test and npm run build each exited 0. Vitest passed 121 tests in 23 files. Vite emitted a 543.34 kB minified customer entry chunk, 165.86 kB gzip, and warned it exceeded 500 kB. The admin, restaurant and driver chunks were 38.92, 47.08 and 15.84 kB minified. |
| Frontend standalone type check | npx --no-install tsc --noEmit exited 0. |
| Backend build and tests | From backend, .\mvnw.cmd -o -B -ntp verify. The first run stalled at Mockito instrumentation in the default sandbox and was stopped. The unchanged retry built the JAR and passed all 60 unit/controller tests. Failsafe exited 1 with 20 class initialization errors because Testcontainers could not find Docker. Zero assertions failed and integration test methods did not run in that attempt. |
| PostgreSQL startup and migration | PostgreSQL 18.6 initdb -A trust --no-locale --encoding=UTF8 created a scratch cluster. postgres.exe -D scratch-db -h 127.0.0.1 -p 55441 bound only to loopback. The packaged JAR ran under SPRING_PROFILES_ACTIVE=migrate,container-migrate, using distinct migrator and runtime roles. One database applied V1–V19 cleanly. A second started with --spring.flyway.target=16, loaded an insert-only copy of the local fixtures, and then migrated to V19 without that flag. Counts remained 800 orders, 800 payments, 10 assignments and 800 notifications across the upgrade. The application role read 40 branches. |
| Browser connection | java -jar backend/target/backend-0.0.1-SNAPSHOT.jar --server.address=127.0.0.1 --server.port=18082 with SPRING_PROFILES_ACTIVE=container-local. From frontend, node node_modules/vite/bin/vite.js --host 127.0.0.1 --port 15173 --strictPort with TAYYAR_API_ORIGIN=http://127.0.0.1:18082. Backend readiness, frontend root and same-origin proxied API health each returned 200. |
| Read-only database plans | psql.exe -X -w -v ON_ERROR_STOP=1 -h 127.0.0.1 -p 55441 -U audit_runtime -d audit_live -f load-tests/module22-explain.sql with PGOPTIONS=-c default_transaction_read_only=on. All 12 plan statements ran with estimated sample scope and measured server execution times of 0.022–2.217 ms. The historical representative SQL can diverge from current request SQL. |
| Privilege catalog | SELECT current_user, has_table_privilege(current_user,'public.flyway_schema_history','UPDATE'), has_schema_privilege(current_user,'public','CREATE') returned audit_runtime, true, false. Migration history was left intact. |
| Frontend advisories | npm audit --json --fetch-retries=0 --fetch-timeout=15000 --ignore-scripts exited 1 for 18 entries, including three critical, six high and nine moderate. These counts include development and propagated entries. See [npm results](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/frontend-npm-audit.json). |
| Backend advisories | python docs/audit/security-osv.py backend/target/backend-0.0.1-SNAPSHOT.jar matched 97 packaged Maven coordinates by checksum, one embedded tools JAR remained unmapped, and three packages matched 11 published advisory IDs. See [OSV results](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/backend-runtime-osv.json). |

The original command logs were local artifacts outside Git. The current configured suite excludes the opt-in local-db tag. The prior engineering turn reported 220 integration methods passed on the same source revision using a disposable PostgreSQL adapter. That run is historical supporting evidence, separate from the unchanged Failsafe and native smoke checks in this audit.

## Local cross-stack results

- **Customer browser.** Public discovery and branch menus loaded. The synthetic customer signed in, used the menu add control via keyboard and reviewed the cart. The API recorded cart POST 201, quote POST 200 and checkout POST 201. The browser showed a confirmation and tracking page for the same order, with 53 EGP merchandise, 21 EGP delivery and 74 EGP cash due. The initial tracking state was PLACED.
- **Restaurant, admin, driver and customer APIs.** The browser order then went through owner accept, start preparation and ready, admin assignment, driver pickup and delivery. The API confirmed DELIVERED, PAID, COMPLETED and AVAILABLE and the customer received the correlated ORDER_DELIVERED notification.
- **Independent recovery check.** The admin browser showed a separate READY FOR PICKUP order with an ACTIVE driver assignment and an explicitly read-only support view. The normal admin recovery API returned DELIVERY_FAILED, FAILED and VOIDED for that fixture. Replaying the exact versioned request returned the same assignment and order version. This confirms FE-01 at the UI/API boundary without conflating it with BE-01's pre-assignment state gap.
- **Negative findings.** Method guards, state machines, and caller/response contracts were reviewed in source. This audit did not attempt to exploit security findings. The ordinary API workflow smoke is evidence for the transitions listed here, not all branches of the product.

## Unverified areas

- Docker image and Compose execution, the current Testcontainers integration methods, and Linux deployment behavior are unverified here. No Docker runtime was available.
- Neither the destructive benchmark wrapper nor the original fixture reset statements was used. Current k6 load, production query behavior, restore time, and resource ceilings remain unmeasured.
- The tracked HTTP smoke was inspected and found stale against the quote contract. The separate synthetic smoke used current APIs.
- There is no checked-in real-browser automation or coverage gate. Chromium was sampled, with no exhaustive responsive, keyboard, screen-reader, contrast, internationalization or cross-browser run.
- No production systems, actual customers, provider secrets, external infrastructure, repository-history secret scanning, or image OS advisory analysis were used.

## Independent finding checks

| Check | Current evidence |
| --- | --- |
| BE-01 pre-assignment recovery | A separate synthetic order was accepted. Owner rejection and customer cancellation both returned 409. The order entered PREPARING and READY_FOR_PICKUP successfully. Admin failure recovery returned 409 DELIVERY_CONFLICT before any assignment existed. Source enumeration found no alternate compensating transition for those states. |
| BE-09 saved address and checkout | The current local API accepted an optional whitespace apartment in address creation (201), set its managed zone (200), created the cart (201) and returned the price quote (200). Checkout with the current quote returned 500 INTERNAL_ERROR. The separate valid-address checkout then succeeded for the same synthetic customer and cart. |
| DB-03 nullable promotion definition | A read-only PostgreSQL SELECT evaluated the relevant percentage CHECK with a missing amount. The expression returned UNKNOWN, reported as true by an IS UNKNOWN test. No promotion rows were inserted or altered. |
| k6 JavaScript parsing | Get-Content -Raw load-tests/main.js piped to node --input-type=module --check returned 0. It checks syntax only. |

The independent API scripts and logs are in the sibling disposable audit workspace. They use only the fixed loopback API and synthetic account fixtures.

The existing opt-in backend database connectivity test passed on the disposable cluster. From backend, with DB_URL, DB_USERNAME and DB_PASSWORD set to the local role, .\mvnw.cmd -o -B -ntp -Plocal-db-smoke -Dtest=DatabaseConnectivityTests test returned 0 with one test and zero failures, errors or skips. The original connectivity log was recorded outside Git.

After verification the audit shut down its API, Vite and PostgreSQL processes through the runner's stop marker. The private scratch directory remains available for audit evidence.

The existing frontend install passed npm ls --all --json with no reported dependency tree problems. That verifies the installed tree. A clean npm ci and its install scripts were not run during this audit.
