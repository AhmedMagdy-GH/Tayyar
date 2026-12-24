# Local portfolio demonstration

This is a dedicated fictional food-delivery marketplace, built from the same backend and frontend Dockerfiles as Tayyar. It uses its own database, credentials, named volume and Compose project. The gateway is exposed only on the host loopback interface. Use it to evaluate the application and reproduce the cash-delivery workflow.

## Start with Docker

Prerequisites are Git, a running Docker engine with Linux containers, current Docker Compose v2 with BuildKit, and access to the public build dependencies. PowerShell 7 is optional for the automated verification. No host PostgreSQL, Maven, Java or Node.js installation is needed.

Run from the repository root:

```sh
docker compose -f demo/compose.yaml config --quiet
docker compose -f demo/compose.yaml up --build --wait
docker compose -f demo/compose.yaml ps --all
```

Open <http://127.0.0.1:18081/>. PostgreSQL and backend have no published host ports. The migration and seed services are expected to exit successfully before the application starts. The sample seed runs as the migration role, checks the expected database and role, refuses to populate an unexpected nonempty database and skips its own existing fixture. Reopening the stack preserves demo history.

If startup fails, inspect the affected service:

```sh
docker compose -f demo/compose.yaml logs postgres migrate seed backend frontend
```

If port 18081 is occupied, stop the other local process or deliberately choose another loopback port in this standalone Compose file. Stop the demo while preserving its data:

```sh
docker compose -f demo/compose.yaml down
```

## Fictional sign-in accounts

All four accounts have the password `Portfolio demo only!`.

| Workspace | Email | Scope |
| --- | --- | --- |
| Customer | `customer@portfolio.example.test` | Menu, cart, checkout, orders, review and notifications |
| Restaurant | `owner@portfolio.example.test` | Nile Kitchen, both branches, menu and orders |
| Driver | `driver@portfolio.example.test` | Driver profile and assigned delivery |
| Administrator | `admin@portfolio.example.test` | Support, dispatch and privileged operational views |

The database and accounts are synthetic, emails use the reserved .test domain and branch/customer phone numbers are unset. Use separate browser profiles or independent private browser sessions for each workspace because all four share one browser origin and a sign-in cookie. The local HTTP profile uses local-development authentication and simulated email. Production administrator sign-in requires password plus WebAuthn. Do not expose this Compose stack externally or reuse its credentials.

## Guided demonstration (8–10 minutes)

1. Sign in as the customer, open Nile Kitchen and select Garden Counter. Browse the Garden Chicken Bowl at 125 EGP. Change to River Counter to illustrate the branch price override, then return to Garden Counter.
2. Add one Garden Chicken Bowl and use the preconfigured Demo home address. Confirm the server quote and cash payment. With no promotion the expected total is 145 EGP (125 merchandise + 20 delivery). Optionally apply `DEMO10` for a 12.50 EGP discount, giving 132.50 EGP. The minimum merchandise order is 80 EGP.
3. Sign in as the restaurant owner, open the Orders queue and find the new order. Accept it, start preparation and mark ready for pickup. Show the order snapshots and status history.
4. Sign in as administrator and find the ready order. Assign the available synthetic driver. Show pending cash, collectible amount and dispatch state on the order detail.
5. Sign in as driver. Open the active delivery, confirm pickup, then confirm delivery after simulated cash collection. Use no real money.
6. Return to the customer order. Show its complete status timeline, PAID cash, notifications and review form. Return to administrator order details and show zero collectible cash alongside the unchanged original payment amount.
7. Optional separate order. Cancel while PLACED as the customer or reject it from restaurant operations. Show the original cash amount still present as VOIDED and zero collectible cash in support.

The fixture has two branches, four menu items, one configured zone, a saved address, a promotion and the four accounts. Opening hours are defined in Africa/Cairo, 00:00–23:59 daily.

## Automated smoke

Use PowerShell 7 from the repository root, before the guided order or after completing it. The customer needs an empty cart and the driver needs to be available.

```powershell
pwsh -NoProfile -File ./demo/verify.ps1
```

The script creates a new fictional order. It checks role access, mandatory quote confirmation, duplicate checkout replay, consumed cart rejection, stale order transition rejection, assignment, pickup, atomic delivery/cash completion, collectible balance, notifications, reviews and favorites. Expect 41 successful HTTP assertions and a final `PORTFOLIO PASS` line.

It refuses non-loopback API URLs and will not overwrite an in-progress demo cart or assignment. No historical data is removed. The [portfolio demo workflow](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/.github/workflows/portfolio-demo.yml) runs on a disposable Docker-capable runner and additionally verifies migrations, initial fixture, repeated seed preservation after checkout, runtime restrictions, actual browser views, relative paths, rendered Mermaid diagrams and screenshot decoding. The same stack assertions are available with Bash, Docker and PowerShell 7 on a freshly started demo database:

```sh
bash demo/verify-stack.sh
```

The stack check expects a clean initial database with zero orders. It creates one synthetic delivered order and preserves that history. See [verification provenance](../docs/portfolio/verification.md).

## Screenshots from the working application

- [Customer catalogue](../docs/portfolio/screenshots/customer.png)
- [Restaurant order actions](../docs/portfolio/screenshots/restaurant.png)
- [Administrator order support and dispatch](../docs/portfolio/screenshots/administrator.png)
- [Mobile driver delivery](../docs/portfolio/screenshots/driver.png)
- [Delivered customer order and paid cash](../docs/portfolio/screenshots/customer-order.png)

The images show a real synthetic order across authenticated workspaces. The automated smoke and screenshot session used disposable native PostgreSQL and a local gateway because the Docker engine was unavailable on the portfolio-preparation host.
