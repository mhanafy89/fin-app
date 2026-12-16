# ADR 0006: MVP defaults for non-blocking choices

- Status: Accepted by product owner (2026-12-16)

| Topic | Default | PRD reference |
|---|---|---|
| Reconciliation | Balances are always derived from the ledger. "Reconcile" takes the actual balance and posts a labeled balance adjustment for the difference. It is shown separately, never as income or spending, and it changes available to assign. It records a reconciled-at timestamp used for staleness. (Phase 1) | FR-002, Journey A step 2, §7.4 |
| Forecast horizon | 30-day default, configurable to 90. No paywall in MVP. Resolves the §7.4 (60) vs §8/§16 (30) conflict. | §7.4, §8, §16 |
| Offline | Online-first MVP. Client-generated idempotency keys from the start, so offline drafts can be added without schema changes. Resolves §3 vs FR-011 (SHOULD). | §3, FR-011 |
| Over-assigning | API rejects unless explicitly confirmed; UI warns and asks | FR-004, Journey A step 4 |
| Budget period | Stored as start and end dates. Calendar month by default; Gregorian periods with Hijri display only (later) | §7.3 |
| Exchange rates | Manual, dated rates only in MVP. For conversions both native amounts are the facts; the rate is derived. A SAR/USD peg may be offered as a suggested rate with its source recorded, never hardcoded. | FR-008, §8 |
| Remittance recipient currency | Free ISO-code metadata on the expense, so currencies outside EGP/SAR/USD (e.g. PKR, INR) can be noted without becoming account currencies | §4, §7.2 |
| Edits | Versioned edits with immutable revision history | §7.1 |
| Authentication | OAuth2 resource server (JWT) from the start. Locally, a dev-only token endpoint signs tokens with a key generated at startup (no secret in source). The real OIDC provider is chosen after the data-residency decision. | §9, §11 |
| Entitlements | Not built in MVP | §8 |
| User time zone | Stored on the user profile; dev default `Africa/Cairo` | §7.3 |
