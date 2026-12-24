# Tayyar portfolio video script

**Target duration: 4 minutes 20 seconds.** Record at 1080p. Start the isolated [Docker demo](../../demo/README.md) before recording, with four separate browser profiles signed into the fictional accounts. Use a new customer order, an empty cart and an available driver. Keep the administrator screen and mobile-width driver screen ready. Use the same order throughout the recording.

| Time | Screen and action | Narration |
| --- | --- | --- |
| 0:00–0:20 | README title, four workspace screenshots, architecture overview | “Tayyar is a food-delivery marketplace with separate customer, restaurant, driver and administrator workflows. I designed the application around reliable cash checkout, tenant isolation and auditable delivery operations.” |
| 0:20–1:00 | Customer catalogue at Nile Kitchen, Garden Counter, add the Garden Chicken Bowl and choose Demo home | “The customer selects a branch, and the backend decides serviceability and effective menu prices. This order has a 125 EGP item and 20 EGP delivery fee. The server returns a quote for the customer to confirm.” |
| 1:00–1:30 | Confirm the 145 EGP cash checkout, show order detail | “The purchase saves the order, item and address snapshots, pending cash payment and immutable receipt in one transaction. A retry with the same checkout key returns the original result, even if the network response was lost.” |
| 1:30–2:05 | Restaurant Orders, accept, start preparation and mark ready | “Restaurant owners and authorized staff operate only within their scope. Version checks and explicit order transitions prevent stale or conflicting updates. The status history preserves an audit trail.” |
| 2:05–2:40 | Administrator ready-order detail, assign Omar Demo and show collectible cash | “Platform operators can assign an available driver to a ready order. At this stage the 145 EGP cash is pending and collectible. The assignment and availability constraints prevent competing assignments.” |
| 2:40–3:10 | Mobile-width driver delivery, pickup, confirm simulated cash and delivery | “The driver can access the assigned delivery. Completing it commits the delivered order, paid cash, completed assignment and available driver together.” |
| 3:10–3:30 | Customer delivered order, then administrator payment detail | “All workspaces now agree. The original cash amount is still 145 EGP, and the collectible balance is zero. Order snapshots and status histories remain intact.” |
| 3:30–4:05 | Architecture diagram, CI and measured results | “The Java 21 and Spring Boot modular monolith uses PostgreSQL and explicit transaction boundaries. The React frontend has typed APIs and lazy role routes. The verified milestone passed 330 backend tests and 153 frontend tests, and four container image scans had zero high or critical findings. Initial JavaScript size fell 33.7%.” |
| 4:05–4:20 | README, evidence and public project link | “The demonstration uses fictional data on local Docker. The full-stack application runs locally. GitHub Pages serves the static documentation. The architecture, reproducible setup, tests and technical case study are documented in the repository.” |

Use a steady cursor and cut pauses between preparation steps rather than speeding up the interface. Hide browser notifications and unrelated tabs. Use the [verified engineering results](verification.md) when showing exact counts and scan context. Do not show real credentials, accounts, personal addresses or environment variables.

## Recording checklist

- The current demo workflow has passed, the demo stack is healthy and all four sessions are signed in.
- A single order ID is visible throughout. Keep the same 145 EGP undiscounted scenario.
- Show both pending and paid cash in the administrator workspace.
- Check the mobile delivery screen and refresh customer/admin after completion.
- Close with the repository and verified CI links. Do not imply live production operation.
