# ADR 0001: Repository layout and technical stack

- Status: Accepted (2026-12-16)
- PRD: §11 Integrations and architecture, §13 NFR-01, NFR-08

## Decision

One repository with:

| Path | Contents |
|---|---|
| `apps/mobile` | React Native, Expo, TypeScript, Expo Router |
| `services/api` | Spring Boot modular monolith, Java 21, Gradle (Kotlin DSL) |
| `docs/product` | PRD (Markdown copy of the source `.docx`) |
| `docs/decisions` | Architecture decision records |
| `docker-compose.yml` | Local PostgreSQL for development only |

Backend libraries and why:

| Library | Reason |
|---|---|
| Spring Web, Validation, Security, OAuth2 resource server | REST API with JWT bearer auth, so a real OIDC provider can replace dev tokens without code changes |
| Spring JDBC (`JdbcClient`) | Ledger SQL stays explicit and reviewable; no ORM dirty-checking around money |
| Flyway | Versioned schema migrations |
| PostgreSQL driver | PRD default store |
| Testcontainers | Tests run against real PostgreSQL, including DB-level ledger constraints. Randomized, seeded reconciliation checks (NFR-01) run as plain JUnit tests against it; jqwik was considered but does not run inside the Spring test context |

Mobile libraries and why:

| Library | Reason |
|---|---|
| `expo-router` | File-based routing (PRD proposal) |
| `i18next`, `react-i18next`, `expo-localization` | Externalized strings, Arabic/English, device-locale default |
| `@tanstack/react-query` | Server-state caching and invalidation; keeps offline-store choice open (PRD §11) |

## Consequences

- No offline database is chosen yet (see ADR 0006).
- Backend modules are Java packages with no cross-module table access except through module services: `money`, `identity`, `ledger`, `budgeting`, `common`.
