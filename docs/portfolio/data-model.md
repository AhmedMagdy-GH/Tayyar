# Entity relationship diagrams

These ERDs show the principal physical relationships in migrations V1–V25. Columns are selected for explanation, and composite foreign keys, history rows, indexes and validation triggers are documented in the migration sources. The full schema is defined by [Flyway migrations](https://github.com/AhmedMagdy-GH/Tayyar/tree/main/backend/src/main/resources/db/migration).

## Identity, catalogue and serviceability

```mermaid
erDiagram
    USERS {
        uuid id PK
        string email UK
        string status
        bigint auth_version
        bigint email_verification_epoch
    }
    USER_ROLES {
        uuid user_id PK, FK
        string role_name PK, FK
    }
    ROLES {
        string name PK
    }
    RESTAURANT_APPLICATIONS {
        uuid id PK
        uuid applicant_id FK
        string status
        int current_revision
    }
    APPLICATION_SUBMISSIONS {
        uuid application_id PK, FK
        int revision PK
    }
    RESTAURANTS {
        uuid id PK
        uuid application_id FK, UK
        string status
        bigint version
    }
    RESTAURANT_MEMBERSHIPS {
        uuid restaurant_id PK, FK
        uuid user_id PK, FK
        string membership_type
        bigint staff_verification_epoch
    }
    BRANCHES {
        uuid id PK
        uuid restaurant_id FK
        string timezone
        string delivery_model
        bigint version
    }
    BRANCH_STAFF_ASSIGNMENTS {
        uuid branch_id PK, FK
        uuid user_id PK, FK
        uuid restaurant_id FK
    }
    BRANCH_OPENING_HOURS {
        uuid branch_id PK, FK
        int weekday PK
        time opens_at
        time closes_at
    }
    RESTAURANT_MENUS {
        uuid id PK
        uuid restaurant_id FK, UK
        bigint version
    }
    MENU_CATEGORIES {
        uuid id PK
        uuid menu_id FK
        uuid restaurant_id FK
    }
    MENU_ITEMS {
        uuid id PK
        uuid category_id FK
        decimal base_price
        boolean available
    }
    BRANCH_MENU_ITEM_OVERRIDES {
        uuid branch_id PK, FK
        uuid item_id PK, FK
        decimal price
        boolean available
    }
    CITIES {
        uuid id PK
        string name
        boolean active
    }
    DELIVERY_ZONES {
        uuid id PK
        uuid city_id FK
        string name
        boolean active
    }
    BRANCH_DELIVERY_ZONES {
        uuid id PK
        uuid branch_id FK
        uuid delivery_zone_id FK
        decimal delivery_fee
        decimal minimum_order
    }
    CUSTOMER_ADDRESSES {
        uuid id PK
        uuid user_id FK
        uuid delivery_zone_id FK
        boolean is_default
        bigint version
    }
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : defines
    USERS ||--o{ RESTAURANT_APPLICATIONS : submits
    RESTAURANT_APPLICATIONS ||--|{ APPLICATION_SUBMISSIONS : revises
    RESTAURANT_APPLICATIONS ||--o| RESTAURANTS : approved_as
    RESTAURANTS ||--|{ RESTAURANT_MEMBERSHIPS : grants
    USERS ||--o{ RESTAURANT_MEMBERSHIPS : belongs_to
    RESTAURANTS ||--o{ BRANCHES : operates
    BRANCHES ||--o{ BRANCH_STAFF_ASSIGNMENTS : permits
    RESTAURANT_MEMBERSHIPS ||--o{ BRANCH_STAFF_ASSIGNMENTS : scopes
    BRANCHES ||--o{ BRANCH_OPENING_HOURS : schedules
    RESTAURANTS ||--o| RESTAURANT_MENUS : owns
    RESTAURANT_MENUS ||--o{ MENU_CATEGORIES : contains
    MENU_CATEGORIES ||--o{ MENU_ITEMS : contains
    BRANCHES ||--o{ BRANCH_MENU_ITEM_OVERRIDES : customizes
    MENU_ITEMS ||--o{ BRANCH_MENU_ITEM_OVERRIDES : effective_at
    CITIES ||--o{ DELIVERY_ZONES : groups
    DELIVERY_ZONES ||--o{ BRANCH_DELIVERY_ZONES : configured_for
    BRANCHES ||--o{ BRANCH_DELIVERY_ZONES : serves
    USERS ||--o{ CUSTOMER_ADDRESSES : owns
    DELIVERY_ZONES o|--o{ CUSTOMER_ADDRESSES : selected_for
```

## Purchase, payment and fulfillment

```mermaid
erDiagram
    USERS {
        uuid id PK
    }
    RESTAURANTS {
        uuid id PK
    }
    BRANCHES {
        uuid id PK
    }
    MENU_ITEMS {
        uuid id PK
    }
    CARTS {
        uuid id PK
        uuid customer_id FK
        uuid branch_id FK
        string status
        bigint version
    }
    CART_ITEMS {
        uuid id PK
        uuid cart_id FK
        uuid menu_item_id FK
        int quantity
        decimal acknowledged_unit_price
    }
    CHECKOUT_RECEIPTS {
        uuid customer_id PK, FK
        string idempotency_key PK
        uuid cart_id FK, UK
        uuid saved_address_id
        uuid order_id FK, UK
        uuid payment_id FK, UK
        bigint cart_version
        string quote_version
        string promotion_code
    }
    ORDERS {
        uuid id PK
        uuid customer_id FK
        uuid restaurant_id FK
        uuid branch_id FK
        string status
        decimal final_total
        bigint version
    }
    ORDER_ITEMS {
        uuid id PK
        uuid order_id FK
        string purchased_name
        decimal unit_price
    }
    ORDER_ADDRESS_SNAPSHOTS {
        uuid order_id PK, FK
        string street
        string delivery_zone_name
    }
    PAYMENTS {
        uuid id PK
        uuid order_id FK
        string method
        string status
        decimal amount
    }
    DRIVER_PROFILES {
        uuid user_id PK, FK
        string state
        bigint version
    }
    DELIVERY_ASSIGNMENTS {
        uuid id PK
        uuid order_id FK
        uuid driver_id FK
        string status
        bigint version
    }
    PROMOTIONS {
        uuid id PK
        uuid restaurant_id FK
        string code
        bigint total_usage_limit
    }
    PROMOTION_REDEMPTIONS {
        uuid id PK
        uuid promotion_id FK
        uuid customer_id FK
        uuid order_id FK, UK
    }
    ORDER_PROMOTION_SNAPSHOTS {
        uuid order_id PK, FK
        uuid promotion_id FK
        decimal discount_total
    }
    USERS ||--o{ CARTS : owns
    BRANCHES ||--o{ CARTS : belongs_to
    CARTS ||--o{ CART_ITEMS : contains
    MENU_ITEMS ||--o{ CART_ITEMS : selected
    USERS ||--o{ ORDERS : places
    RESTAURANTS ||--o{ ORDERS : receives
    BRANCHES ||--o{ ORDERS : fulfills
    USERS ||--o{ CHECKOUT_RECEIPTS : scopes_key
    CARTS ||--o| CHECKOUT_RECEIPTS : consumed_by
    ORDERS ||--o| CHECKOUT_RECEIPTS : recorded_in
    PAYMENTS ||--o| CHECKOUT_RECEIPTS : recorded_in
    ORDERS ||--|{ ORDER_ITEMS : snapshots
    ORDERS ||--o| ORDER_ADDRESS_SNAPSHOTS : snapshots
    ORDERS ||--o{ PAYMENTS : records
    USERS ||--o| DRIVER_PROFILES : provisioned_as
    ORDERS ||--o{ DELIVERY_ASSIGNMENTS : dispatched_by
    DRIVER_PROFILES ||--o{ DELIVERY_ASSIGNMENTS : serves
    RESTAURANTS ||--o{ PROMOTIONS : defines
    PROMOTIONS ||--o{ PROMOTION_REDEMPTIONS : redeemed
    USERS ||--o{ PROMOTION_REDEMPTIONS : uses
    ORDERS ||--o| PROMOTION_REDEMPTIONS : applies
    ORDERS ||--o| ORDER_PROMOTION_SNAPSHOTS : preserves
    PROMOTIONS ||--o{ ORDER_PROMOTION_SNAPSHOTS : captured_as
```

Order item, address and payment records are created together at successful checkout. An address snapshot keeps the purchased delivery context, and the receipt's saved-address ID is historical request identity without a foreign key. A customer may later delete the original address. A successful checkout always produces one payment, even though the foundation supports creating an order and payment through separate domain primitives.

## Integrity controls and supporting records

| Boundary | PostgreSQL guarantees and supporting entities |
| --- | --- |
| Identity and access | Unique normalized email, role membership key, auth-version revocation, staff email-verification epoch; invitations and administrator MFA grants/challenges, credentials and audit tables |
| Tenant scope | Composite foreign keys prevent menu overrides and branch grants crossing restaurants; a deferred constraint requires a restaurant owner |
| Purchase | Partial unique active cart per customer; immutable consumed cart and receipt; unique cart, order and payment receipt references; exact decimal amounts; order item and address snapshots |
| Fulfillment | One active assignment per driver and per order via partial unique indexes; explicit state transition guards; append-only order, payment, driver and assignment histories |
| Promotions | Unique code per restaurant, typed discount constraints, one redemption per order; limits checked transactionally under the relevant locks |
| Engagement and support | Reviews linked to delivered orders, customer/restaurant favorites, recipient-scoped notifications with deduplication, admin audit log |
| Financial reporting | V25 collectibility view separates original payment amount from collectible cash and preserves voided and historical records |

The design includes legal-hold and retention prototype tests under the test resources. The shipped schema ends at V25, with no active retention job or production deletion mechanism.

See [order and payment foundation](../order-payment-foundation.md), [checkout contract](../checkout.md) and [order lifecycle](../order-lifecycle.md).
