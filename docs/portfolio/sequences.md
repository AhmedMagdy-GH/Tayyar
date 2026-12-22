# Key interaction sequences

These diagrams follow the current API and transaction boundaries. Each database transaction is local to the modular monolith.

## Checkout and permanent replay

```mermaid
sequenceDiagram
    actor C as Customer
    participant UI as React
    participant API as Checkout controller
    participant S as Checkout service
    participant DB as PostgreSQL
    C->>UI: Confirm selected items and address
    UI->>API: POST /checkout/quote
    API->>S: Calculate authoritative quote
    S->>DB: Read cart, prices, branch, zone and promotion
    S-->>UI: Total and quote version
    C->>UI: Confirm cash purchase
    UI->>API: POST /checkout + idempotency key
    API->>S: Find committed receipt
    S->>DB: Read by customer and key
    alt Existing matching receipt
        S-->>UI: Original 201 receipt
    else Key reused for different purchase
        S-->>UI: 409 conflict
    else New purchase
        API->>S: Admit fresh purchase
        rect rgb(226, 244, 234)
            Note over S,DB: One write transaction
            S->>DB: Lock customer and recheck receipt
            alt Concurrent matching request already committed
                DB-->>S: Existing receipt
            else Purchase still new
                S->>DB: Lock/revalidate cart and purchase dependencies
                S->>DB: Verify quote and promotion eligibility
                S->>DB: Insert order, item/address/promotion snapshots
                S->>DB: Insert PENDING cash, histories, redemption if applied
                S->>DB: Consume cart and insert receipt
            end
            S->>DB: Commit
        end
        S-->>UI: Original or newly committed 201 receipt
    end
```

The rate limits distinguish receipt recovery from new purchases. A changed price, stale cart or unconfirmed quote leads to a conflict and customer reconfirmation. Any failed write rolls back the purchase as a whole. The immutable receipt survives deletion of the saved address and has no replay expiry.

## Four-workspace cash fulfillment

```mermaid
sequenceDiagram
    actor C as Customer
    actor R as Restaurant operations
    actor A as Administrator
    actor D as Driver
    participant API as Domain services
    participant DB as PostgreSQL
    C->>API: Checkout CASH
    API->>DB: PLACED, PENDING, history and receipt
    R->>API: Accept, start preparation, mark ready
    API->>DB: Versioned transitions and notifications
    A->>API: Assign available driver to ready order
    API->>DB: ACTIVE assignment, BUSY driver, history and notification
    D->>API: Confirm pickup
    API->>DB: OUT_FOR_DELIVERY and history/notification
    D->>API: Confirm collected cash and delivery
    rect rgb(226, 244, 234)
        Note over API,DB: Single completion transaction
        API->>DB: Validate assignment, versions and PENDING cash
        API->>DB: DELIVERED order and PAID payment
        API->>DB: COMPLETED assignment and AVAILABLE driver
        API->>DB: Write histories and notification, commit
    end
    API-->>D: Completion receipt
    C->>API: Read order and payment
    API-->>C: Delivered, paid
    A->>API: Inspect order for support
    API-->>A: Original amount; zero collectible cash
```

Pre-dispatch cancellation/rejection voids uncollected pending cash in the same transaction as the order transition, with payment history and any applicable notifications. An administrator may close a failed assigned delivery only after confirming no cash was collected. Paid cash remains recorded for financial recovery. See the [full lifecycle](../order-lifecycle.md).

## Scoped restaurant staff invitation

```mermaid
sequenceDiagram
    actor O as Restaurant owner
    actor S as Invited customer
    participant API as Identity and restaurant services
    participant DB as PostgreSQL
    participant M as Email adapter
    O->>API: Invite scoped staff by email
    API->>DB: Authorize owner, store hashed invitation
    API->>M: Send invitation link
    S->>API: Open invitation and authenticate
    Note over S,API: Link viewing is separate from acceptance
    S->>API: Explicitly accept invitation
    API->>DB: Lock and validate identity, expiry, scope and token
    API->>DB: Create scoped membership and record verification
    API-->>S: Staff access within authorized scope
    O->>API: Revoke membership / grant
    API->>DB: Update scope and security version
```

See [staff invitation rules](../staff-invitations.md) and [administrator passkey and recovery design](../administrator-mfa.md). Real mailbox delivery and real authenticator ceremonies still require staging evidence.
