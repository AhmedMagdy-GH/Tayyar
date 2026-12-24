# Tayyar frontend

The React application serves customers, restaurant teams, drivers, and platform admins.

## Run locally

Use Node.js 24 and [pnpm 12.29.0](https://github.com/pnpm/pnpm/releases/tag/v12.29.0). Install the standalone release for your platform and place its executable on PATH. Start the backend using the [developer Compose instructions](../docs/docker-deployment-readiness.md).

```bash
pnpm install --frozen-lockfile --ignore-scripts
pnpm run dev
```

The Vite development server proxies `/api` to `http://localhost:8080`. Override the backend origin with `TAYYAR_API_ORIGIN` or the browser-facing prefix with `VITE_API_BASE_URL`.

- Live API: `http://localhost:5173/`
- Explicit visual preview: `http://localhost:5173/?demo=true`

The preview mode is intentionally URL-gated and displays a persistent notice so local presentation content cannot be mistaken for server data.
Use same-origin HTTPS outside localhost for browser authentication with Secure session cookies.

## Implemented scope

- React 19, TypeScript, Vite, Tailwind CSS v4, React Router, and TanStack Query
- Responsive homepage at 390, 768, 1024, and 1440px
- Responsive restaurant details and paginated-menu presentation
- Typed Discovery API integration for restaurants, branches, menus, and delivery zones
- Customer registration, login, current-session recovery, and real server logout using HttpOnly cookie sessions
- Cookie-session fetches (`credentials: include`) and reusable CSRF mutation preparation through `/api/v1/auth/csrf`
- Server-owned cart reads and versioned mutations, explicit cross-branch replacement, availability warnings, and price reconfirmation
- Structured saved-address create, edit, delete, default selection, and manual delivery-zone assignment
- Address-aware restaurant and branch discovery using only backend-supported `addressId` and `zoneId` filters
- Customer order history/details, notifications, reviews, checkout confirmation, and protected customer navigation
- Paginated real favorites plus shared add/remove controls on discovery cards and restaurant detail
- Read-only account overview with shortcuts to orders, saved addresses, favorites, and notifications
- Shared loading, safe error, empty, navigation, search, restaurant card, artwork, and quantity states
- Keyboard focus styling, semantic landmarks, labelled controls, and reduced-motion support
- A dedicated, mobile-first Driver area at `/driver`, protected for DRIVER sessions only
- Session-derived Driver profile state with exact OFFLINE/AVAILABLE actions and BUSY lockout
- Active-assignment discovery, pickup/destination snapshots, branch phone, delivery instructions, and server-authoritative CASH collection amount
- Versioned pickup and delivery commands with authoritative refetches, explicit stale-conflict handling, no automatic mutation retries, and confirmed completion state
- Controlled Driver polling (15 seconds active, 20 seconds waiting, stopped while hidden/offline/terminal)
- Restaurant operations at `/restaurant`, including branch settings, menu management, staff, and orders
- Platform administration at `/admin`, including users, applications, restaurants, orders, driver oversight, and audit records
- Lazy restaurant, driver, and admin routes

Menu management keeps its API, request and response types, cache keys, forms, and styles in `src/restaurant/menu/`.

## Verification

Run `pnpm run lint`, `pnpm test`, `pnpm run build`, and `pnpm audit --audit-level high` before merging frontend changes.

`pnpm-lock.yaml` is the authoritative dependency lock. CI and Docker use the same
checksum-pinned pnpm release and a frozen install with lifecycle scripts disabled.
The migrated lock preserves the previous npm dependency versions and integrity
hashes, including the checksummed package containing the optional bundled WASM files.

Protected customer routes include `/cart`, `/addresses`, `/checkout`, `/orders`, `/notifications`, `/favorites`, and `/account`. They require a real customer session and preserve a safe intended route through login. `/driver`, `/driver/deliveries`, and `/driver/deliveries/:orderId` require the DRIVER role and never ask for a Driver/user identifier.

Favorites use the real paginated `/api/v1/favorites` contract. Discovery controls share one bounded `size=100` query so a restaurant grid does not issue one request per card. If an account has more than 100 favorites, only the first 100 IDs are known on discovery until the customer opens a paginated favorites page; this is the deliberate bounded tradeoff for the current backend contract.

`GET /api/v1/users/me` is the only current-user profile endpoint. No supported profile-update endpoint exists, so `/account` is intentionally read-only and contains no fake save action.

## Backend gaps represented as presentation fallbacks

Discovery DTOs do not currently provide imagery, cuisine tags, ratings, review counts, or promotional badges. Live API cards therefore use local fallback artwork and omit unsupported metadata. Preview mode supplies clearly labelled demo values for visual validation.

Demo mode remains visual-only for unsupported discovery metadata. It does not fake authentication, cart ownership, saved addresses, checkout, orders, notifications, reviews, favorites, or account data. Preview restaurant IDs cannot be favorited. No JWTs or browser storage are used for authentication, cart state, or favorites.

## Deliberately deferred

Profile editing, driver history, item/package summaries, customer contact details, live location, routing, ETA prediction, delivery reattempts, and restaurant-operated delivery are deferred.
