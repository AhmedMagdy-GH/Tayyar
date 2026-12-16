# Current order and delivery lifecycle

Platform delivery starts with a confirmed checkout. The table follows the live
customer, restaurant, driver, and administrator endpoints and their side effects.
Amounts and purchase history remain on the original order and payment records.

| Actor and action | Order outcome | Payment and dispatch | In-app notification |
| --- | --- | --- | --- |
| Customer confirms cash checkout | `PLACED` | A `PENDING` cash payment is created | None at checkout |
| Customer cancels their `PLACED` order | `CANCELLED` | The early cancellation endpoint changes the order state only | None |
| Restaurant rejects a `PLACED` order | `REJECTED` | The early rejection endpoint changes the order state only | Customer |
| Restaurant accepts, starts preparation, or marks an order ready | `ACCEPTED` then `PREPARING` then `READY_FOR_PICKUP` | Cash remains pending | Customer on each step |
| Administrator assigns an available driver to a ready platform-delivery order | `READY_FOR_PICKUP` | Assignment becomes `ACTIVE` and driver becomes `BUSY` | Assigned driver |
| Assigned driver confirms pickup | `OUT_FOR_DELIVERY` | Active assignment and pending cash are retained | Customer |
| Assigned driver confirms delivery and cash collection | `DELIVERED` | Cash becomes `PAID`, assignment becomes `COMPLETED`, and driver becomes `AVAILABLE` | Customer |
| Administrator closes an assigned order at `READY_FOR_PICKUP` or `OUT_FOR_DELIVERY` after confirming no cash was collected | `DELIVERY_FAILED` | Pending cash becomes `VOIDED`, assignment becomes `FAILED`, and driver becomes `AVAILABLE` | Customer |
| Administrator cancels an unassigned `ACCEPTED`, `PREPARING`, or `READY_FOR_PICKUP` order | `CANCELLED` | Pending cash becomes `VOIDED` and eligible applied promotion usage is restored once | Customer and active restaurant owners |

Use the current order and assignment versions on recovery commands. The administrator
must record a reason. Collected and noncash payments require a separate financial
recovery workflow. Preserve order, payment, and assignment history for support and
reconciliation. A driver can read a private completion receipt after an interrupted
response. The terminal states recognized by the foundation are `DELIVERED`,
`DELIVERY_FAILED`, `PAYMENT_FAILED`, `REJECTED`, and `CANCELLED`. The current
checkout accepts cash for platform delivery.

- [Customer and restaurant order actions and administrator cancellation API](order-operations.md)
- [Driver operations, authorized reads, and assigned-delivery recovery API](driver-operations.md)
