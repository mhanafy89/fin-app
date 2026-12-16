# ADR 0003: One budget pool per currency (decision B1)

- Status: Accepted by product owner (2026-12-16)
- PRD: §7.3 ("Income is assigned once to a budget currency context"), §7.1 budget allocation, FR-004, FR-008

## Context

The PRD does not say whether a monthly budget uses one currency or several. A single base-currency budget would bring exchange-rate movement into every category balance, which is risky with a volatile currency such as EGP.

## Decision

- Each currency the user holds has its own **available to assign**.
- Allocations are keyed by category, budget period **and currency**, so one category can hold balances in several currencies.
- Spending consumes the category balance in the **funding account's currency**.
- The only way money moves between pools is a real conversion transaction with both native amounts recorded (Phase 1).
- Consolidated reporting-currency totals are display-only, with a stated rate, source and date. A missing rate shows "not converted" and never assumes 1:1.
- The mobile UI shows one pool until the user has accounts in more than one currency.

## Rules implemented in slice 1

For currency `C`:

- Inflows to assign = opening balances of asset accounts + income, dated on or before the end of the viewed period.
- `available_to_assign(C)` = inflows to assign − all assignments in `C`, across all periods.
- `category_available(cat, C, P)` = assignments up to and including `P` + activity up to and including `P` (positive and negative balances carry over).
- Invariant for the current period: Σ category available + Σ future-period assignments + available to assign = Σ asset account balances in `C`.
- Assignments are allowed for the current and future periods only. Past periods are read-only until rollover rules land in Phase 1.
- Assigning more than available to assign is rejected (`409 OVER_ASSIGN`) unless the request explicitly confirms it (PRD FR-004, "cannot silently exceed").

## Deferred to Phase 1

- Configurable overspending rollover (FR-005). Slice 1 carries negative balances forward as-is.
- Category transfers, custom period start day.
