# Finapp

Manual-first personal finance and budgeting for Egypt and Saudi Arabia (UAE later).
Product spec: [docs/product/PRD.md](docs/product/PRD.md). Decisions: [docs/decisions](docs/decisions).

## Status: slice 3 (record income, assign it, spend it; transfers and conversions; reconciliation)

- **API** (`services/api`): accounts with opening balances, income and expense entry, categories,
  a monthly zero-based budget with one pool per currency, own-account transfers and FX
  conversions with optional fees, and balance reconciliation with stale-balance flags.
  Double-entry journal in PostgreSQL.
- **Mobile** (`apps/mobile`): Plan, Accounts, New account, Add transaction, Transfer and
  Reconcile screens in Arabic (RTL) and English.

Not yet built: edits and reversals, reference exchange rates and consolidated reporting, credit
and installments, commitments, forecast, Zakah, real authentication, offline. See ADRs 0003 to 0008.

## Prerequisites

- JDK 21, Docker (for PostgreSQL and the Testcontainers tests), Node.js 20+
- Xcode with an iOS Simulator, or Android Studio with an emulator

## Run locally (synthetic data only)

```bash
docker compose up -d postgres
```

```bash
cd services/api && ./gradlew bootRun --args='--spring.profiles.active=dev'
```

```bash
cd apps/mobile && npm install && npx expo start
```

The `dev` profile signs short-lived tokens at `POST /dev/token` with a key generated at startup.
It never runs outside `dev`; other profiles need
`SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI` and refuse to start without it.

For a quick check in a browser, `npm run web -- --port 8081` in `apps/mobile` works against the
dev API (the `dev` profile allows CORS from `http://localhost:8081` only). The web build is a
development aid, not a target: the over-assign confirmation uses a native alert, which does
nothing on web.

The mobile app calls `http://localhost:8080` by default. On a physical device or Android
emulator, set `EXPO_PUBLIC_API_URL` (for example `http://10.0.2.2:8080` on the Android emulator).

## Checks

```bash
cd services/api && ./gradlew test
```

```bash
cd apps/mobile && npm test && npm run typecheck && npx expo lint
```

## API

All `/api` routes need a bearer token. Create requests need an `Idempotency-Key` header
(8 to 128 characters); replaying it returns the original resource with `Idempotent-Replayed: true`.
Money is `{"amount": "350.50", "currency": "EGP"}`: decimal strings, never floats.

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/accounts` | Create an asset account, optional opening balance |
| GET | `/api/accounts`, `/api/accounts/{id}` | Accounts with derived balances, `lastReconciledAt` and `stale` |
| POST | `/api/accounts/{id}/reconciliations` | Reconcile to the actual balance; a difference posts a balance adjustment (not income or spending) |
| GET | `/api/accounts/{id}/reconciliations` | Reconciliation history, newest first |
| POST | `/api/categories` | Create a category |
| GET | `/api/categories`, `/api/categories/{id}` | Categories |
| POST | `/api/transactions` | Record `INCOME` or `EXPENSE` (expense needs `categoryId`) |
| GET | `/api/transactions/{id}` | One income or expense (a transfer's fee is an expense) |
| POST | `/api/transfers` | Own-account transfer (same currency, equal amounts) or conversion (both native amounts kept; executed rate derived); optional categorized fee; `confirmOverAssign` required to convert assigned money |
| GET | `/api/transfers/{id}` | One transfer or conversion with rate and fee |
| GET | `/api/budget/periods/{yyyy-MM-01}?currency=EGP` | Monthly plan for one currency pool |
| PUT | `/api/budget/periods/{yyyy-MM-01}/categories/{id}/assigned` | Set assigned amount; `confirmOverAssign` required to exceed available to assign |

Errors are RFC 9457 problem details with a stable `code` (for example `OVER_ASSIGN`,
`UNSUPPORTED_PRECISION`, `FUTURE_DATE`, `IDEMPOTENCY_KEY_REUSED`).
