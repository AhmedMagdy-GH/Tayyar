# Tayyar Engineering Cheat Sheet

**In one sentence:** Tayyar is a four-workspace food-delivery marketplace that uses a Java modular monolith and PostgreSQL to keep checkout, dispatch, and cash settlement consistent.

[Handbook PDF](Tayyar-Software-Engineering-Handbook.pdf) · [Editable handbook](Tayyar-Software-Engineering-Handbook.md) · [Run the demo](../demo/README.md)

## Lifecycle at a glance

1. The four roles use the React app to discover, prepare, dispatch, and complete an order. The server checks role and resource scope.
2. The customer confirms a server quote. Checkout atomically records immutable purchase snapshots, pending cash, a consumed cart, and a durable receipt.
3. The restaurant advances the order and an administrator assigns an eligible driver. Driver completion closes the order, cash, and assignment together.
4. Cancellation, rejection and delivery failure follow scoped recovery rules. Original payment amount and history survive a void. The collectible amount reflects the current eligible balance.

## Design decisions at a glance

| Question | Short answer |
| --- | --- |
| Why a modular monolith? | Clear feature ownership with ordinary calls and one transaction for related writes. A service split would need explicit reconciliation guarantees. |
| Why locks, versions, and unique keys? | Locks serialize current writes. Versions detect stale intent. Constraints enforce invariants across all writers. |
| How do retries stay safe? | A matching committed checkout key replays the original summary. Changed identity conflicts. Old consumed keys retain protection. |
| Why snapshots? | A menu or address edit must never rewrite the financial or fulfillment facts of an order. |
| How is a tenant protected? | Check role and current resource scope on the backend. Composite keys protect cross-tenant relationships in storage. |
| What changed performance? | Lazy workspace chunks, bounded staff controls, and fewer discovery queries. The measurements are tied to their synthetic fixtures. |
| What did you verify? | Real PostgreSQL transactions, four browser workspaces, receipt retries, and release controls. Live infrastructure still needs separate staging evidence. |

## Verified evidence

- 154 frontend, 69 backend unit/controller, and 261 PostgreSQL integration tests passed at the merged MVP revision. [CI](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510099737)
- All 41 Docker HTTP assertions, four browser workspaces and 25 migrations passed. [Demo verification](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510099630)
- Frontend lockfile, runtime image scans and restricted container checks passed. Builder scans passed on the identical approved PR tree. [Runtime evidence](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51510181243) · [Builder evidence](https://github.com/AhmedMagdy-GH/Tayyar/actions/runs/51503135635)

**Staging evidence still needed** includes physical passkeys, real mail, live networking and infrastructure, restore/rollback, representative load, and real-device accessibility. [Acceptance checklist](qa/mvp-acceptance.md#staging-verification-checklist)
