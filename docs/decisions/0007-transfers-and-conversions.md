# ADR 0007: Own-account transfers and FX conversions (slice 2)

- Status: Accepted as default (2026-12-16). Items marked **default** are the implementer's
  recommendation and can be revisited.
- PRD: §7.1, §7.2, Journey B, FR-003, FR-008, Appendix A ("Same-currency own-account transfer",
  "FX conversion with fee", "External remittance")

## Scope of this slice

- Same-currency transfers and cross-currency conversions between two of the user's own asset
  accounts, recorded as completed, with an optional fee.
- **Deferred:** pending, partial or delayed settlement, failed transfers and reversals (they need
  the edit and correction model); dated manual or provider rates and consolidated
  reporting-currency views; FX gain/loss reporting; transfers involving liability accounts
  (ADR 0004).

## Rules

1. **One endpoint, type derived.** `POST /api/transfers` takes source and destination accounts
   and amounts. Same currency gives a `TRANSFER`, which requires equal amounts. Different
   currencies give a `CONVERSION`. The accounts must differ and both must belong to the user.
2. **Both native amounts are the facts.** The rate is derived:
   destination amount ÷ source amount in major units, stored with 12 decimal places
   (`NUMERIC(30,12)`, half-even), with rate source `EXECUTED`. The amounts are never recomputed
   from the rate.
3. **Journal.** A transfer posts −source and +destination account lines. A conversion
   balances each currency through the `FX_CLEARING` system account:
   −source / +FX_CLEARING in the source currency, and +destination / −FX_CLEARING in the
   destination currency.
4. **Fees are a separate, linked expense transaction** in the same database transaction. Fee
   lines can then never be mistaken for principal, and the fee counts once in its category
   (Appendix A).
   - The fee is charged to either the source or the destination account, in that account's
     currency.
   - The fee needs a category.
   - **Default:** `sourceAmount` is the principal converted, excluding the fee. The account is
     debited principal + fee when the fee is on the source.
5. **Budget effect (ADR 0003 pools).**
   - A same-currency transfer changes neither available to assign nor any category.
   - **Default:** a conversion moves money between pools through *available to assign*. The
     source pool's available to assign drops by the source amount; the destination pool's
     rises by the destination amount.
   - Assigned category money does not move with it. Re-assign in the destination pool after
     converting.
6. **Over-assign guard.** If a conversion would make the source pool's available to assign
   negative, it is rejected with `409 OVER_ASSIGN` unless `confirmOverAssign` is true
   (consistent with FR-004).
7. **Third-party remittances stay expenses**, not transfers (§7.2). Recording the recipient's
   received amount and currency as metadata is deferred.

## Open question for product

Should a conversion be able to carry assigned money with it? For example, SAR assigned to
"Family support" could become EGP in the same category. This would mean system-generated
assignment moves linked to the transaction. It isn't needed for correctness, so it's left out
until there's evidence users need it.
