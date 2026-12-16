# ADR 0002: Ledger and money representation

- Status: Accepted (2026-12-16)
- PRD: §7.1, §7.2, FR-002, FR-003, FR-008, NFR-01, NFR-06

## Money

- Persisted as `bigint` minor units plus an ISO 4217 code. The exponent comes from the `currency` table (EGP, SAR, USD = 2). Binary floating point is never used for money.
- At the API boundary, amounts are decimal strings: `{"amount": "350.50", "currency": "EGP"}`. Input with more decimals than the currency allows is rejected, not rounded.
- Maximum magnitude per amount: 999,999,999,999.99 in major units, so sums stay far from `bigint` limits and the mobile client never needs floats.
- The mobile client normalizes Arabic-Indic digits (٠–٩) and the Arabic decimal separator (٫) before sending.

## Journal

- A user-visible transaction (`txn`) owns two or more `journal_line` rows.
- Each line uses a signed `amount_minor`: positive = debit, negative = credit.
- A deferred PostgreSQL constraint trigger enforces that every transaction's lines sum to zero per currency at commit.
- Each line targets either a user `account` or a system account: `OPENING_BALANCE_EQUITY`, `INCOME`, `EXPENSE`. Later: `FX_CLEARING`, `BALANCE_ADJUSTMENT`.
- Categories are a dimension on `EXPENSE` lines, not ledger accounts.
- An account's balance is always derived as the sum of its journal lines. The account row stores no balance.
- An opening balance is posted as an `OPENING_BALANCE` transaction (account vs. opening-balance equity). It is cash to assign for asset accounts, and is never reported as income.

| Transaction | Lines |
|---|---|
| Opening balance (asset) | +account, −OPENING_BALANCE_EQUITY |
| Income | +account, −INCOME |
| Expense | −account, +EXPENSE (with category) |

## Writes

- Every create request carries an `Idempotency-Key` header. A replay with the same body returns the original resource (`200`, header `Idempotent-Replayed: true`). The same key with a different body returns `422`.
- Corrections use versioned edits with immutable revision history (added in Phase 1; slice 1 has no edits).
- Every row is owned by a user. Every query filters by the authenticated user; another user's resource returns `404`.

## Slice 1 limits

- Transaction dates cannot be in the future in the user's time zone. Scheduled and expected income belong to the forecast (Phase 2, PRD §7.3).
