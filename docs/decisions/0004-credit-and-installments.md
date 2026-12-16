# ADR 0004: Credit cards, installments and debt (decision B2)

- Status: Accepted by product owner (2026-12-16). Implementation planned for Phase 2.
- PRD: FR-002 (account types), FR-005 (cash vs. credit overspending), §7.3, Journey C, Appendix A

## Context

FR-002 lists only cash, bank, wallet and other accounts, yet FR-005 requires telling cash overspending from credit overspending, and Journey C covers installments. Without explicit rules, a purchase, the card payment and a payment commitment could each count as spending.

## Decision

1. Spending is recognized **once, at purchase**, in its category, whether funded by cash or credit.
2. A credit purchase from a funded category moves that amount into the liability account's **payment reserve** (a system category per liability account).
3. A credit purchase beyond the category's funds is **credit overspending**. It adds to debt and does not reduce next period's available to assign. Cash overspending does.
4. A card or installment payment is a **transfer** from an asset account to the liability account. Interest and fees are separate expenses.
5. Installment plans, BNPL and loans are **liability accounts** holding the remaining principal. A commitment funds the payment reserve; the payment consumes that reserve once; the forecast shows the due outflow once.
6. A refund goes back to the original category and reduces the liability.

## Consequences

- The `account` table has a `kind` column (`ASSET` or `LIABILITY`) from slice 1. Only asset types are accepted until Phase 2.
- Assumption (to confirm): credit cards and simple installment plans ship within the MVP, in Phase 2.
