# ADR 0008: Reconciling manual account balances

- Status: Accepted as the slice 3 default (2026-12-16). Builds on ADR 0006 "Reconciliation".
- PRD: FR-002, FR-003 (adjustment records), §7.1 ledger, §7.4 stale balances, Appendix A "Stale account balance".

## Context

The app is manual-entry first, so an account's ledger balance drifts from the real balance whenever
the user forgets or mistypes an entry. Balances are always derived from the journal (ADR 0002), so
reconciliation must never overwrite a balance. It must post an explicit, labeled entry.

## Decision

1. **One action, "Reconcile":** `POST /api/accounts/{id}/reconciliations` with the actual balance
   in the account's currency and an `Idempotency-Key`. It reconciles as of now: the ledger balance
   is every posted line on the account, and the effective date is today in the user's time zone.
2. **Difference posts a balance adjustment.** When actual ≠ ledger, a transaction of type
   `ADJUSTMENT` posts `account +difference` and the system account `BALANCE_ADJUSTMENT −difference`.
   It has no category and is never income or spending. Transaction lists label it "Balance
   adjustment".
3. **Matching balance posts nothing.** When actual = ledger, no journal entry is written, but the
   reconciliation is still recorded so the balance stops being stale.
4. **Budget effect.** An adjustment changes available to assign in the account's currency pool,
   up or down, on its effective date (ADR 0006). It does not touch category activity. No
   over-assign confirmation is required: the user is reporting reality, not choosing to spend.
   If available to assign goes negative, the Plan shows it, as it already does.
5. **Record.** Each reconciliation stores the ledger balance, actual balance, adjustment
   transaction (if any) and timestamp. Rows are immutable. History is available at
   `GET /api/accounts/{id}/reconciliations`, newest first.
6. **Staleness.** Accounts expose `lastReconciledAt` (latest reconciliation, or account creation
   when the opening balance was the last stated balance) and `stale` when that is older than
   30 days (`finapp.reconciliation.stale-after`, ISO-8601 duration). The forecast will reuse this
   flag (PRD §7.4).
7. **Concurrency.** The account row is locked for the reconciliation, so an entry posted at the
   same time cannot slip between reading the ledger balance and posting the difference.

## Assumptions (to confirm)

- The 30-day stale threshold is a default. The PRD asks for a stale indicator but sets no period.
- Reconciling as of a past statement date, undoing a reconciliation, and marking individual
  transactions as cleared are deferred. Corrections come with versioned edits (ADR 0006 "Edits").

## Consequences

- `txn.type` gains `ADJUSTMENT` and `journal_line.system_account` gains `BALANCE_ADJUSTMENT` (V3).
- The budget invariant (category available + future assigned + available to assign = asset
  balance) still holds, because adjustments count as inflows to assign.
