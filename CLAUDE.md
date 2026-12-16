# Project Instructions

## Product source of truth

- Read `docs/product/PRD.md` before making product or architecture changes. If the PRD is stored elsewhere, use its actual project path.
- Treat the PRD as the product specification. Keep implementation aligned with it and flag contradictions or missing decisions.
- Distinguish confirmed decisions from assumptions. State assumptions in your response and document material decisions in the project.
- Ask me only about decisions that block a safe or coherent implementation. Recommend a reasonable default for other open choices.

## Confirmed product direction

- Initial markets: Egypt and Saudi Arabia. UAE is a later expansion.
- MVP currencies: EGP, SAR, and USD. AED support is planned with the UAE expansion.
- Mobile app: React Native with Expo and TypeScript. Expo Router is a proposed routing choice.
- Backend defaults: Spring Boot modular monolith and PostgreSQL.
- MVP is manual-entry first. Do not add bank connectivity, payment or remittance execution, investment advice, or an AI financial coach unless I explicitly approve a scope change.
- Keep core budgeting and the basic Zakah module free.

## Financial data rules

- Preserve every account and transaction in its native currency. Store currency codes and amounts with fixed-point or integer minor-unit precision; never use binary floating point for money.
- Do not silently convert or overwrite source amounts. Retain the exchange rate, rate source, effective date, and any user override.
- Internal transfers and currency conversions are not income or spending. Track fees separately. A payment to another person is not an internal transfer.
- Keep forecast values visibly separate from posted balances. Show assumptions and missing or stale exchange rates.
- Avoid double counting commitment contributions, purchases, credit-card payments, refunds, and debt payments. If the relevant behavior is unspecified, flag the decision and propose an explicit rule.

## Zakah boundaries

- Implement only methodology rules that have qualified review and a recorded version.
- Explain included assets, deductions, valuation date, nisab basis, hawl status, rate, and rounding.
- Preserve prior calculation snapshots when rules change.
- Do not invent religious guidance or present an estimate as a fatwa or proof of payment. Flag ambiguous cases for review.

## Engineering workflow

- Inspect the relevant code, project instructions, and current behavior before editing.
- Work in small, complete slices with clear acceptance criteria. Avoid broad rewrites and unnecessary dependencies.
- Keep secrets out of source control, logs, and examples. Use synthetic financial data in development.
- Add or update focused tests for changed financial rules and important user flows. Run relevant checks before reporting completion.
- Update documentation when architecture, API behavior, or product decisions change.
- Before finishing, summarize what changed, key assumptions, and the checks run. Call out unresolved decisions plainly.
