# Middle East Personal Finance and Budgeting App

Product requirements document

Version 1.0 | 13 December 2026 | Product and engineering working specification

A mobile-first household finance product inspired by zero-based budgeting and designed for multi-currency, cross-border lives, recurring commitments, forward cash planning, and transparent Zakah support.

| Document status | Decision posture | Initial product hypothesis |
|---|---|---|
| Draft for product and technical review | Defaults and regional compliance assumptions are explicit; confirm before implementation. | Egypt and Saudi Arabia at initial launch; UAE in a later expansion; manual-first MVP; Arabic and English; cross-border budgeting. |

### How to use this PRD

This document is a buildable starting point, not a substitute for country-specific legal advice, banking-provider approval, or qualified Zakah review. Requirements marked “MUST” define MVP behavior. “SHOULD” indicates a strong post-MVP expectation. Each uncertain regulatory or religious rule is represented as a configurable dependency rather than embedded as an unreviewed assumption.

The proposed mobile stack is React Native with Expo and TypeScript, with Claude AI used as a development assistant rather than an application dependency. Spring Boot and PostgreSQL remain proposed backend defaults. Revisit these choices if team expertise, platform requirements, or hosting constraints point elsewhere.

## 1. Executive summary

Build a regional personal finance product that helps people decide what their money must do before spending it, while showing the household’s real position across currencies, countries, and upcoming obligations. The product borrows the behavior-changing principle behind envelope and zero-based budgeting, but differentiates through cross-border household planning, financial commitments, cash-flow forecasting, strong Arabic and English experiences, and a free Zakah planning module.

The MVP should work without bank connectivity. Users can manually create accounts, record transactions, allocate income to categories, plan future commitments, and see a projected spendable balance. The ledger must preserve source-currency facts and distinguish transfers and conversions from income and expense. Bank aggregation, shared household access, AI assistance, and deep automation follow only after validation and jurisdiction/provider review.

Zakah is a foundational free capability. It provides an explainable estimate, asset and liability inputs, configurable scholar-reviewed methods, lunar-year tracking, reminders, and payment tracking. It must not present itself as a religious ruling or imply that a reserve allocation or forecast equals payment.

## 2. Product vision, outcomes, and principles

### Vision

Give individuals and households a clear, trusted plan for money that crosses accounts, currencies, borders, and family obligations.

### Product principles

- Plan first: assign available funds to purposeful categories before treating the remainder as spendable.
- Preserve financial truth: original currency, dates, amounts, and transfer relationships remain auditable.
- Make uncertainty visible: forecasts and Zakah estimates show their assumptions and confidence, never false precision.
- Manual-first access: essential budgeting and Zakah remain usable without account aggregation.
- Regional by design: Arabic and English, RTL layouts, local calendars, regional currency formats, and remittance scenarios are core UX.
- Trust over extraction: no sale of personal financial data; free access to the basic Zakah workflow.

### Outcome measures (initial hypotheses)

| Outcome | Metric | Initial success signal to validate |
|---|---|---|
| Activation | New users create a plan, account, and first allocation in the first session | At least 50% complete an initial plan within 24 hours |
| Planning habit | Weekly active planners with a current month allocation | At least 40% of activated users review the plan weekly |
| Control | Users report that they know their safely spendable amount | Improvement in in-app pulse survey over baseline |
| Commitment readiness | Upcoming commitments funded by due date | Increasing share of commitments with a funded plan |
| Retention | 30-day retained activated users | Cohort trend supports ongoing utility |
| Trust | Manual correction rate, deletion/export completion, Zakah method transparency events | No unresolved high-severity trust or data integrity issue |

Targets are hypotheses, not public commitments. Establish baselines during a closed beta and segment by country, language, acquisition channel, and household type.

## 3. Scope and boundaries

### MVP in scope

- Arabic and English mobile app for Egypt and Saudi Arabia at initial launch. Support EGP, SAR, and USD accounts and transactions in MVP; user-selectable reporting currency. UAE and AED localization follow in a later expansion.
- Account creation, profile, secure authentication, device/session management, and user data export/deletion workflows.
- Manual account balances and transaction entry; income, expense, transfer, conversion, refund, split, recurring, and adjustment types.
- Zero-based monthly budgeting with categories, available-to-assign calculation, carryover, overspending handling, and category activity.
- Commitments planner for recurring bills, installments, family support, and irregular planned expenses.
- Deterministic near-term forecast based on recorded balances, budgets, and scheduled commitments; explain assumptions.
- Savings goals and basic monthly reports.
- Free Zakah estimate, due-date and hawl tracking, asset/debt questionnaire, methodology version, and payment tracking.
- Accessible offline read and draft entry with safe sync; visible sync state.

### Out of scope for MVP

- Initiating payments, remittances, credit, deposits, investment advice, brokerage, or storing payment credentials.
- Direct bank connectivity unless an authorized provider, legal basis, and commercial approval are confirmed.
- Automated SMS scraping, screen scraping, or credential collection.
- Investment portfolio valuation, business accounting, tax filing, or merchant payments.
- AI-generated financial decisions or religious rulings.
- A UAE launch is out of scope for the initial release; defer it to a later country-specific expansion with separate compliance, localization, provider, and support gates.
- A shared household ledger in v1; design data model for future collaboration but keep the first release single-owner.

## 4. Users and jobs to be done

| Persona | Needs and context | Job to be done |
|---|---|---|
| Cross-border earner | Earns in Egypt or Saudi Arabia and supports relatives or pays obligations across EGP, SAR, USD, and other currencies. | “Show what I can safely spend after transfers, fees, FX differences, and commitments.” |
| Household planner | Coordinates salary, school fees, rent, installments, insurance, and shared expenses. | “Help me provision gradually for large bills and avoid payment-date surprises.” |
| Irregular-income worker | Income arrives on variable dates or amounts; must prioritize essentials. | “Help me assign each payment and understand a conservative runway.” |
| Zakah planner | Holds cash, gold, investments, receivables, and debts; wants a transparent estimate. | “Show what I entered, which method applies, what remains uncertain, and when to review.” |
| Privacy-first manual user | Does not want to connect a bank or share credentials. | “Let me get value with manual entry and keep my data under my control.” |

## 5. Information architecture and core journeys

### Primary navigation

Home · Plan · Transactions · Commitments · Zakah · Reports · Settings. Accounts and goals are accessible from Plan and Home. Keep primary actions reachable in both LTR and RTL layouts.

### Journey A: first plan

1. Create account, choose Arabic or English, country/region, base display currency (EGP in Egypt or SAR in Saudi Arabia by default), and Gregorian/Hijri display preference.
2. Create one or more accounts with native currency and opening balance; explain that account balances may be manually maintained.
3. Choose starter categories or create a personal category group.
4. Enter available income and assign it to categories; show remaining unassigned funds and warn when allocations exceed available cash.
5. Add a commitment and/or goal; show monthly provision and next due date.
6. Land on Home with account balances, category remaining amounts, next commitments, and clearly labeled forecast.

### Journey B: record cross-border spending

1. Select the source account and enter amount in its native currency, transaction date, payee, and category.
2. For a remittance or own-account transfer, create linked outflow and inflow legs; capture sent amount, received amount, currencies, rate, provider fee, and settlement status.
3. Show the effect on the source account, destination account, category, and reporting-currency view separately.
4. Allow pending, completed, reversed, and corrected states without deleting the audit history.

### Journey C: plan a lumpy commitment

1. Create amount, currency, due date, recurrence, priority, and optional category/account.
2. Choose funding style: fixed contribution, distribute remaining amount over periods, or user-defined schedule.
3. App calculates a suggested contribution using remaining obligation divided by remaining funding periods; user can override.
4. Forecast includes planned contributions and due outflow without double counting.
5. On payment, link the actual transaction to the commitment; reconcile underfunded, overfunded, late, cancelled, or changed amounts.

### Journey D: Zakah estimate

1. Open free Zakah module and select a scholar-reviewed methodology available for the user’s locale.
2. Enter eligible asset classes, ownership dates, valuation currency/date, debts and receivables using method-specific prompts.
3. Review included/excluded items, nisab basis and price source, hawl status, rate, rounding, and unresolved items.
4. See an estimate with calculation breakdown and “not a religious ruling” notice; save a snapshot tied to method/rule version.
5. Set reminder; track planned reserve separately from payments; record payment date, amount, currency, recipient note (optional), and receipt reference.

## 6. Functional requirements

| ID | Area | Priority | Requirement | Acceptance criteria summary |
|---|---|---|---|---|
| FR-001 | Identity and profile | MUST | User can register, authenticate, recover access, set locale, base currency, and calendar preference. | Unauthenticated callers cannot read or mutate private resources; session revocation takes effect. |
| FR-002 | Accounts | MUST | Create cash, bank, wallet, and other manual accounts with one native currency and opening balance. | Account balance equals opening balance plus posted ledger entries; archived accounts remain in history. |
| FR-003 | Transactions | MUST | Create, edit, split, categorize, search, and attach notes to income, expense, transfer, conversion, refund, and adjustment records. | Edits preserve audit history; totals reconcile to account activity and category activity. |
| FR-004 | Budget plan | MUST | Allocate available funds to categories by month; display assigned, activity, available, and unassigned amounts. | Allocation cannot silently exceed available funds; user can explicitly assign future income only as forecast, not cash. |
| FR-005 | Carryover and overspending | MUST | Carry unspent category amounts by configurable budget rule; identify cash overspending versus credit spending. | Month rollover preserves prior-period snapshots and explains how negative balances are handled. |
| FR-006 | Commitments | MUST | Manage one-time and recurring obligations with due dates, cadence, amount/currency, funding plan, status, and reminders. | Skipped, changed, paused, cancelled, missed, and paid occurrences are represented distinctly. |
| FR-007 | Forecast | MUST | Show expected balances and available-to-spend based on current balances, scheduled income, budget activity, and commitments. | Forecast is deterministic, date-bounded, and explains included assumptions; not labeled as actual balance. |
| FR-008 | Currencies and FX | MUST | Store native amounts and rates for conversions; support manual rate and optional dated provider rate. MVP currency set: EGP, SAR, USD; add AED with UAE expansion. | No implicit conversion overwrites source amounts; rate source/time and user override are retained. |
| FR-009 | Zakah | MUST | Provide free estimate, method selection, eligible asset/debt inputs, nisab/hawl status, reminders, snapshots, and payment tracking. | Each estimate can be reproduced from stored input and rule version; unresolved treatment is clearly disclosed. |
| FR-010 | Localization | MUST | Arabic/English translation, RTL, localized dates, digits preference, currencies, pluralization, and accessible controls. | Language switch does not change stored financial values or category meaning. |
| FR-011 | Offline behavior | SHOULD | Permit viewing cached data and capturing a draft transaction offline. | Conflict resolution never silently drops or duplicates a posted transaction; user sees pending sync state. |
| FR-012 | Export and deletion | MUST | Export transactions, accounts, commitments, and Zakah snapshots in documented formats; request account deletion. | Export is scoped to the user and generated securely; deletion follows retention/legal hold rules and reports completion state. |
| FR-013 | Notifications | SHOULD | Configure due-date and review reminders with timezone-aware quiet hours. | No sensitive amount is shown in push content by default; expired or changed obligations update reminders. |
| FR-014 | Analytics and consent | MUST | Capture privacy-minimized product events and user consent/preferences. | No transaction memo, payee, account identifier, or raw balance is sent to analytics. |

## 7. Detailed domain rules and edge cases

### 7.1 Ledger and account model

Use an append-oriented double-entry journal as the authoritative source of posted account movement. A user-visible transaction may map to two or more journal lines. Journal entries balance within the transaction currency or carry explicit FX clearing legs for conversions. Category budget activity is a separate projection from account balance. Corrections use reversal/adjustment entries or versioned edits with an audit record; never silently destroy financial history.

| Object | Required data / rule |
|---|---|
| Money amount | Integer minor units plus ISO currency code and currency exponent. Do not use binary floating point. Preserve entered precision and reject unsupported precision. |
| Transaction | User, effective date, created/updated timestamps, type, status, memo/payee optional, idempotency key, source channel, audit version. |
| Journal line | Account, debit/credit direction, native amount/currency, optional counter-account, conversion link, FX rate and source where applicable. |
| Budget allocation | User, budget month, category, amount/currency, source allocation; distinct from future-income forecast. |
| FX valuation | Rate pair, rate value, effective timestamp, provider/source, retrieval time, manual override flag. Historical report uses stored transaction rate or explicit valuation snapshot. |
| Precision | Round only at explicit currency boundary using configured minor-unit rules; retain exact rate precision sufficient to reproduce the result. |

### 7.2 Transaction and FX cases

Own-account transfer in the same currency changes account balances but is neither income nor expense and should not consume a spending category.

Currency conversion between owned accounts records source amount, destination amount, executed rate, fee, and settlement status. The conversion principal is not income/expense; fee is an expense category if the user chooses. FX gain/loss is separately visible in reporting and never silently changes the original ledger amount.

Cross-border remittance to another person is an expense/commitment from the sender’s perspective; optional recipient-side tracking is a separate household feature. Do not misclassify a third-party remittance as an internal transfer.

Partial and delayed settlement: retain expected and settled amounts; allow multiple settlement legs, fees, exchange-rate changes, failed transfers, and refunds.

Refunds link to the original spending when known; partial refund reduces category activity but cannot exceed the original without a warning.

Split transaction amounts must sum exactly to the source transaction amount at the currency’s minor-unit precision.

Duplicate imports in future integrations use provider transaction identifiers plus conservative fingerprinting; never auto-delete on fuzzy match.

Backdated transactions recalculate affected budget periods and forecasts while preserving the original creation timestamp and notifying the user of changed historical results.

Pending card authorization and posted transaction are distinct; later phase supports matching/replacing pending with posted without double counting.

Negative balances and overdrafts are represented; forecasts show deficit risk rather than clamping to zero.

### 7.3 Budget month and cash availability

Budget period timezone and start day are user-configurable; default to calendar month in the user’s selected locale.

Only cleared, available money is “available to assign.” Expected salary, reimbursements, or uncollected receivables appear in forecast and cannot be allocated as current cash unless user explicitly opts into a separate planning view.

Income is assigned once to a budget currency context. Cross-currency category views require a selected valuation date/rate and disclose FX movement.

Overspending is categorized as cash-funded, credit-funded, or unclassified when account types permit; rollover behavior is configurable and explained.

A category transfer records the source and destination category and cannot create or destroy total assigned funds.

Commitment provisioning is a planned category allocation; payment consumes the category once. Prevent the forecast from subtracting both the provision and the actual payment as two separate obligations.

### 7.4 Forecast rules and cases

MVP forecast horizon: configurable 30–90 days, default 60. Forecast is a scenario projection, not a guarantee. Inputs include cleared starting balances, known recurring income, known transaction schedules, planned commitment contributions, due payments, and user-entered one-off events. Each event has actual, scheduled, or scenario status.

Show base case and optionally a conservative case that excludes uncertain income; clearly label the assumptions and horizon.

If exchange rates are missing, preserve native-currency forecast and show “not converted”; do not assume parity.

If rates change, show local-account forecast unchanged and consolidated view recalculated only for the chosen rate date.

If scheduled date falls on a weekend or holiday, keep user-entered date unless local business-day adjustment is an explicit user setting.

Variable utilities or school costs can use user-entered ranges or prior history, but forecast must show range and source rather than a precise unsupported number.

Commitment amount changes, missed contributions, pauses, early payment, or partial payment immediately recalculate the projected shortfall.

Forecast confidence degrades when manual balances are stale; display last-reconciled date and a stale-data indicator.

Never describe projected funds as “safe to spend” without subtracting known commitments and explaining unplanned spending is excluded.

### 7.5 Zakah rules and governance

The app provides a calculation aid only. Qualified scholars must approve each methodology, its asset/debt inclusion rules, nisab basis, hawl handling, rounding, and language. Qualified local counsel must review any jurisdiction-specific references. No rule is released as authoritative based solely on product or engineering interpretation.

| Area | Product boundary |
|---|---|
| Asset classes | Prompt separately for cash, bank deposits, gold/silver, trade goods, receivables, investments, and personal-use assets. Do not assume all assets qualify. Personal-use jewelry and investment instruments require method-specific treatment. |
| Liabilities/debts | Ask type, amount, due date, and method-specific eligibility. Do not automatically subtract all debt or all future installments. |
| Nisab | Store selected gold/silver standard, weight, live/manual price source, valuation date, currency conversion, and rule version. If price data is unavailable or stale, allow manual input and disclose. |
| Hawl | Support lunar-date tracking and user-selected start date; explain differing methods for asset additions and continuity. Gregorian reminders may coexist but must not silently replace Hijri calculations. |
| Rate and rounding | Rate and rounding are method-configured; 2.5% may be used only when approved by the selected method. Calculation precision and rounding point are explicit. |
| Result | Show asset-by-asset inclusion, deductions, nisab status, hawl status, rate, formula, valuation date, and estimate. Flag incomplete inputs and ambiguous cases. |
| Snapshot | Store immutable inputs, method ID/version, reference data version, result, and timestamp. Rule updates create a new estimate; they do not rewrite history. |
| Payment | Planned savings are not payment. Payment records are user-entered and do not certify religious discharge. Partial payments and multi-currency payments are tracked distinctly. |
| Governance | Maintain named reviewer credentials/role, approval date, supported locale, cited reference materials, change log, and re-review schedule. Withdraw or deprecate a method with user notice if guidance changes. |

The MVP may ship only a narrow set of methodology configurations that have completed review. If no method has been approved for a locale, let the user record assets and receive a clear “method unavailable; consult your trusted authority” state rather than calculate an unreviewed total.

## 8. Freemium entitlements

Keep the core behavior and basic Zakah access free. Monetize automation, depth, collaboration, and convenience after proving retention. Pricing is intentionally not specified because willingness to pay, app-store economics, tax treatment, and market comparisons require validation.

| Capability | Free | Plus (proposed) | Household (proposed) |
|---|---|---|---|
| Manual accounts and transactions | Core, no short-term account cap; manual entry | Unlimited plus richer import/export | All Plus capabilities |
| Budgeting | Core monthly zero-based plan and categories | Advanced templates and longer history | Shared household plan |
| Currencies | Native currency per account; basic cross-currency visibility with user-entered rates | Multiple saved rate sources, deeper multi-currency reports | Shared multi-currency household view |
| Commitments | Basic recurring bills, due dates, and reminders | Installment schedules, funding scenarios, longer horizon | Shared ownership and permissions |
| Forecasting | Basic 30-day deterministic view | Longer horizon, scenarios, ranges | Household-level scenario planning |
| Goals and reports | One or limited goals; basic monthly summary | Unlimited goals, advanced trends and exports | Shared goals and household reports |
| Zakah | Free calculator/estimate, method disclosure, reminders, snapshots, manual payment tracking | No paywall on core calculation; optional advanced history/export only | Household member views only if method and privacy design support it |
| Bank connections | Not included unless sponsored/free provider economics support it | Eligible region/provider connections as add-on entitlement | Connections subject to provider limits |
| Automation and AI | Manual categorization and basic rules | Advanced rules and optional explainable insights | Shared workflows; AI remains bounded and opt-in |

Entitlement rules: grandfather user data after downgrade; never delete or hide historical financial records. If a feature becomes read-only at a tier limit, preserve export and allow reducing usage. Avoid blocking access to prior Zakah snapshots, basic budgeting, or data deletion.

## 9. Security, privacy, and reliability

| Requirement | MVP expectation |
|---|---|
| Data minimization | Collect only data needed for account, ledger, commitments, Zakah, support, and consent. Avoid bank credentials entirely in manual-first MVP. |
| Authentication | Use a mature OIDC-compatible identity service or Spring Security flow; short-lived access tokens, refresh-token rotation, device/session listing and revoke. MFA/passkeys should be supported by the identity layer. |
| Authorization | Tenant isolation at API and database access layers; verify ownership on every resource; deny by default. Future household roles require explicit permission matrix and tested revocation. |
| Encryption | TLS in transit; encrypted managed storage/backups; secrets in managed secret store; avoid sensitive values in logs and crash reports. |
| Application security | Threat model; input validation; rate limits; CSRF protection where applicable; dependency scanning; secure mobile storage for refresh credentials; jailbreak/root signals are risk inputs, not sole access controls. |
| Privacy controls | Clear purpose and consent for analytics/notifications; export, correction, and deletion flows; retention schedule; region-aware data residency review. |
| Auditability | Record authentication, export/deletion, consent, rule changes, and financial edits without placing full sensitive content in audit logs. |
| Reliability | Idempotent write operations, transactional ledger posting, backup/restore drills, observable sync failures, documented RPO/RTO targets before launch. |
| Accessibility | Screen reader labels, dynamic text, color contrast, RTL support, keyboard navigation where supported, clear error recovery. |
| Incident response | Document owner, severity levels, containment, investigation, user/regulator notification decision tree, and provider escalation before production. |

## 10. Compliance and external dependencies

The initial launch scope is Egypt and Saudi Arabia, with the UAE planned for a later expansion. This is a product planning assumption, not a legal conclusion. Obtain separate counsel assessments for each launch market before production, especially before adding financial connectivity or cross-border data processing.

| Dependency | Decision / evidence needed |
|---|---|
| Country and legal entity | Initial user residency, operating entity, launch territory, cross-border processing, applicable consumer/privacy/e-commerce requirements. |
| Financial activity boundary | Counsel and regulator/provider review of whether aggregation, financial advice, payment initiation, remittance, lending, or open finance activity triggers licensing/partner obligations. MVP excludes these activities. |
| Open banking provider | Before connectivity: provider authorization by market, permitted data scope, user consent flows, refresh/revocation, outage handling, contractual liability, retention, and security evidence. |
| Privacy and residency | Map personal/financial data, lawful basis/consent, retention, deletion exceptions, processors, international transfers, breach duties, and data-hosting requirements. |
| Consumer disclosures | Terms, privacy notice, estimates/forecast language, pricing/subscription cancellation, complaints, and support language reviewed locally. |
| App stores and payments | Subscription taxes, invoicing, currency display, cancellation, refunds, age constraints, and app-store policy. |
| Zakah content | Independent scholar review and source traceability per methodology and language; do not imply endorsement without written approval. |
| Notifications and messaging | Consent, sender registration/local messaging rules, quiet hours, and sensitive-content safeguards. |
| Localization | Arabic translation review, locale-specific dates/number formatting, name/address input, accessibility, and support coverage. |

No claim about current licensing or regulatory status is made in this PRD. Verify current requirements with primary regulators and qualified local counsel at the time of launch.

## 11. Integrations and architecture

### Proposed technical defaults

| Layer | Proposed choice | Design note |
|---|---|---|
| Mobile | React Native + Expo + TypeScript | Shared iOS/Android app; Expo Router is a reasonable routing default; keep state management and offline database choices open until a thin vertical slice is validated. Use Expo development builds once native libraries or app-specific native configuration are needed; Expo Go is for early prototyping. |
| Backend | Spring Boot modular monolith | REST API, domain modules, clear transaction boundaries; avoid microservices until scale/team boundaries justify them. |
| Persistence | PostgreSQL | ACID ledger posting, constraints, migrations, tenant isolation strategy, immutable audit records. |
| Offline store | SQLite-based React Native library compatible with Expo | Encrypted sensitive local state where available; outbox pattern and idempotent synchronization. Validate native module compatibility before selection. |
| Identity | OIDC-compatible provider | Keep auth separate from financial domain; no self-built password crypto. |
| Notifications | FCM/APNs abstraction | Avoid sensitive amount or payee details in lock-screen payloads. |
| Analytics | Privacy-minimized event pipeline | Prefer aggregate events; no raw transaction text/amounts; consent and retention controls. |
| Hosting | Cloud provider selected after residency/legal review | Infrastructure as code, managed secrets, backups, monitoring, environment separation. |

### Backend modules

- Identity and profile; account and ledger; budgeting; commitments; forecasting; Zakah rules and snapshots; notifications; entitlements; export and deletion.
- Keep calculation modules deterministic and versioned. Use decimal/fixed-point arithmetic in backend domain code and integer minor units for persisted money.
- Use transactional outbox for notifications and future integrations so external failures do not partially post ledger activity.
- API writes accept idempotency keys; responses include resource version and stable identifiers.
- Separate analytical event stream from transaction database; never expose raw ledger tables directly to analytics tools.

### Integration sequence

1. MVP: manual entry, local reminders, secure export, optional user-uploaded CSV with preview and confirmation.
2. After validation: statement import with mapping templates, duplicate review, and explicit posting confirmation.
3. Then: authorized aggregation partner per approved market, with consent dashboard, per-provider status, refresh controls, and disconnect/delete behavior.
4. Later: receipt OCR or AI-assisted classification only with user review, privacy disclosure, and correction feedback.

## 12. Analytics and experimentation

| Event | Purpose | Privacy rule |
|---|---|---|
| onboarding_completed | Measure activation friction | Locale, app version, and coarse cohort only |
| plan_created / allocation_saved | Measure core planning use | Do not send category label or amount |
| transaction_added | Measure manual-entry success | Send source type and outcome only; no payee, memo, or value |
| commitment_created / paid / missed | Measure obligation planning | Send cadence/type taxonomy only; no amount or named creditor |
| forecast_viewed | Understand forecast utility | No projected value in analytics |
| zakah_estimate_completed | Measure module usability | No asset values, result amount, or selected private notes |
| export_requested / deletion_requested | Monitor trust workflows | Record status and latency, not exported content |

Experiments require a hypothesis, guardrail, exposure definition, and privacy review. Guardrails include crash-free sessions, ledger correction rate, forecast misunderstanding reports, deletion/export completion, and Zakah calculation complaints. Do not optimize solely for paid conversion at the expense of trust or user financial control.

## 13. Non-functional requirements

| ID | Requirement | Acceptance target for MVP |
|---|---|---|
| NFR-01 | Financial correctness | All money calculations use fixed-point/decimal rules; property-based reconciliation checks are part of engineering verification. |
| NFR-02 | Latency | Typical read/write API p95 under 500 ms excluding external dependencies; establish service-level monitoring. |
| NFR-03 | Availability | Set a launch SLO after hosting design; planned maintenance and outage messaging are user-visible. |
| NFR-04 | Localization | All user-facing strings externalized; no hard-coded LTR assumptions; RTL test coverage for critical journeys. |
| NFR-05 | Accessibility | Critical flows usable with screen readers and enlarged text; errors are announced and actionable. |
| NFR-06 | Auditability | Every posted financial mutation is attributable and reconstructable; Zakah outputs pin rules and reference data version. |
| NFR-07 | Portability | User can export machine-readable records plus human-readable summary without subscription requirement. |
| NFR-08 | Maintainability | Domain rules have explicit owners, versioning, migration strategy, and architecture documentation. |

## 14. MVP release plan and gates

| Phase | Scope | Exit gate |
|---|---|---|
| Discovery / alpha | Validate user workflows, Arabic/English prototypes, ledger semantics, commitments and Zakah review process. | Country and user segment chosen; sample scenarios reconcile; scholar reviewer engaged; counsel scope assessment started. |
| MVP build | Manual accounts and ledger, budgeting, commitments, forecast, free Zakah module, localization, export/deletion. | Acceptance tests pass for money movement, FX, budget rollover, commitment forecast, and method-version reproducibility; security review completed. |
| Closed beta | Small invited cohort, hand-held onboarding, support and data correction monitoring. | No unresolved critical ledger errors; qualitative evidence that core plan/commitment flow solves a recurring need. |
| Initial public launch | Egypt and Saudi Arabia release with market-specific onboarding, support, and disclosures. | Compliance sign-off for both countries; operational readiness; backup/restore and incident runbooks exercised. |
| UAE expansion | UAE-specific localization, AED defaults, provider review, support, and privacy assessment. | UAE compliance and data-processing review; Arabic/English experience validated; operational readiness confirmed. |
| Growth automation | CSV/import refinements, authorized bank provider, household sharing, richer forecast. | Provider/legal/security review, consent controls, permission model, and economics validated. |
| Regional expansion | Additional country, local currency, language, date behavior, compliance and support. | Per-country launch checklist approved; localized methods and data processing reviewed. |

Do not treat an estimated schedule as a commitment until team size, design maturity, regulatory scope, bank partner availability, and Zakah reviewer availability are known.

## 15. Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Scope spread across many countries | Delayed launch and shallow localization | Limit first release to Egypt and Saudi Arabia; UAE follows after country-specific validation; manual-first. |
| Ledger or FX errors | Loss of trust and incorrect financial decisions | Double-entry journal; fixed-point arithmetic; reconciliation invariants; reproducible corrections; extensive scenario review. |
| Forecast misunderstood as guaranteed cash | Users overspend or miss obligations | Label projection, show assumptions, stale balance warning, conservative mode, explain exclusions. |
| Zakah method ambiguity | Religious harm, reputational damage | Scholar governance, narrow approved methods, transparent breakdown, no forced answer for ambiguous inputs. |
| Bank integration and licensing complexity | Launch delay and regulatory exposure | Exclude direct access from MVP; use authorized partner only after counsel approval. |
| Low manual-entry retention | Core product may feel burdensome | Test quick entry, recurring templates, CSV import, reminders; do not assume SMS capture is viable. |
| Freemium limits damage trust | Users cannot maintain a complete view | Do not gate basic budgeting, manual transactions, export/deletion, or core Zakah; grandfather data. |
| Household privacy conflict | Exposure of private spending or coercive access | Keep single-owner MVP; design future role-based sharing with granular consent and revocation. |
| Stale exchange rates | Misleading consolidated net position | Show rate source/date; manual override; allow native-currency view; mark stale values. |
| Data breach or misuse | Personal and financial harm | Minimize collection, encrypt, isolate tenants, limit logs, test incident response, independent security review. |

## 16. Open decisions and explicit assumptions

| Decision | Working assumption in this PRD | Confirm before |
|---|---|---|
| Initial launch markets | Egypt and Saudi Arabia; UAE planned as the next expansion. | Market-specific residency, provider selection, legal review, and public launch |
| MVP currencies | EGP, SAR, and USD are supported for accounts and transactions; user selects reporting currency. AED is added with the UAE market release. | Currency validation, FX handling, forecast and Zakah valuation |
| Regional launch sequence | Egypt and Saudi Arabia launch together; UAE follows after validation. | Market-specific support, compliance, and integration readiness |
| Primary user segment | Individuals managing household money across borders; single-owner account in MVP. | Research recruitment and onboarding |
| Base currency and localization | User-selectable base currency; EGP default for Egypt and SAR default for Saudi Arabia; user may choose another reporting currency, including USD. Arabic and English. | Prototype validation and regional content |
| Manual vs bank-connected | Manual-first MVP; CSV import later; authorized aggregation only after approval. | MVP scope freeze |
| Zakah methodology | Only methodology configurations reviewed by qualified scholars; otherwise no numeric estimate. | Public release of any method |
| Subscription pricing | No fixed prices; test tiers and localized price points after value validation. | Monetization launch |
| Household collaboration | Design for later; not shipped in first single-owner MVP. | Data model commitment and family plan |
| Forecast horizon | Basic 30-day view default; user can choose up to 90 days if data quality permits. | Forecast UX and performance |
| AI | Excluded from MVP; if added, constrained to explainable calculations and user-controlled data. | Any AI feature |
| Regulatory characterization | Not determined; legal counsel assesses each activity and market. | Any production financial-data integration |

### Essential product question

The proposed initial launch is Egypt and Saudi Arabia, with the UAE in the next expansion phase. Before implementation, confirm the operating entity, data residency and cross-border processing approach for Egypt and Saudi Arabia, and validate support capacity and Zakah review coverage in both. Add the UAE only after its own launch gate is met.

## Appendix A. Acceptance scenario catalogue

| Scenario | Expected result |
|---|---|
| Same-currency own-account transfer | Source decreases and destination increases by equal amount; no category spending or income; balances reconcile. |
| FX conversion with fee | Source and destination native amounts retained; rate and fee visible; principal not income/expense; fee categorized once; consolidated rounding explained. |
| External remittance | Sender outflow categorized once; beneficiary transfer is not treated as owned-account movement; failed/partial settlement handled. |
| Month rollover with unspent budget | Remaining category funds carry according to user setting; prior month report remains reproducible. |
| Cash overspending | Category deficit visible; funded/credit treatment explained; no hidden negative balance correction. |
| Commitment changed after funding | Future contribution recalculates; previous contributions remain; user sees shortfall or surplus. |
| Paid commitment linked to transaction | Commitment occurrence closes and actual payment reduces cash/category once; forecast excludes duplicate due event. |
| Stale account balance | Forecast labels last reconciliation and warns that spendable balance may differ from actual. |
| Missing exchange rate | Native balances remain available; consolidated total marks conversion unavailable and never uses 1:1. |
| Zakah method version update | Old snapshot remains unchanged; new estimate references new method version; user can compare disclosures. |
| Ambiguous Zakah asset/debt input | Estimate identifies unresolved item and either excludes it or presents approved method-specific scenarios; never silently guesses. |
| Zakah partial payment | Payment history sums separately from estimated obligation; outstanding amount recalculates with a clear date and currency context. |
| Offline duplicate retry | Idempotency prevents duplicate posting after reconnect; unresolved conflict requires user action. |
| Account deletion request | Export choice offered; deletion state, retention exception if any, and completion are communicated. |
| Arabic RTL and currency formatting | Navigation, charts, amount entry, signs, mixed Arabic/Latin identifiers, and accessibility labels remain understandable. |

## Appendix B. Technical glossary

| Term | Meaning in this PRD |
|---|---|
| Available to assign | Cash-backed funds not yet assigned to budget categories. |
| Native currency | Currency in which an account or transaction is actually denominated. |
| Base/reporting currency | User-selected currency used for consolidated summaries; valuation is date- and rate-dependent. |
| Commitment | Expected future obligation with amount, timing, and funding plan. |
| Provision | Budget allocation accumulated toward a future commitment; not a payment. |
| Forecast | A projection based on explicit known and assumed events; not a posted balance. |
| Hawl | Lunar-year holding period concept whose exact treatment depends on a reviewed methodology. |
| Nisab | Threshold condition evaluated under a selected, versioned methodology and valuation basis. |
| Rule version | Immutable version identifier for calculation logic and reference data used in an estimate. |
