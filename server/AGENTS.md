# Server agent guide

Java 21 / Spring Boot backend; Maven 3.9+, Spring MVC/Security, Spring Data JDBC, Flyway, and springdoc. The React client uses REST; notifications are intended to use SSE.

## Commands

Run from `server/`:

```sh
mvn spring-boot:run       # Start server
mvn --batch-mode test     # Run tests
mvn --batch-mode verify   # Build, test, package
```

Use `clean test` after package moves to remove stale classes. HTTP integration tests bind local ports; no development server is needed.

## Architecture and security

- Follow [architecture](docs/ARCHITECTURE.md) and [layout](docs/REPOSITORY.md); see the [README](../README.md) for setup details.
- Follow [coding style](docs/CODING.md) for coding style and requirements.
- Group code by feature and mirror production packages in tests. Put controllers and HTTP exception advice in `feature.rest`, and service implementations in `feature.impl`. Avoid unrelated package migrations.
- Require authentication for protected APIs and game resources. Preserve explicit public routes, restricted pending-confirmation sessions, cookies, CSRF, owner checks, and credential invalidation.
- Follow documented resource paths and annotate nested OpenAPI enums with `@Schema`.

## Persistence and delivery

- Default: file-backed H2; `local` profile: PostgreSQL; tests: in-memory H2 with Flyway. Keep SQL/migrations compatible with both databases; H2 tests alone do not prove PostgreSQL compatibility.
- Keep account/token/outbox updates transactional; preserve optimistic versions and account-before-outbox lock ordering.
- Send SMTP outside transactions, after claiming commits; complete/retry only with matching lease ownership. Never log passwords or confirmation/recovery codes.

## Tests and API contracts

- Mirror existing `RANDOM_PORT` / `test` profile integration tests. Scheduled delivery is disabled unless a test enables it.
- Preserve independent cookie stores, CSRF headers, and redirect assertions in browser helpers. Verify HTTP responses and persisted state.
- Run relevant checks and report limitations. Documentation-only changes need link/diff checks.
- Tests export OpenAPI to `target/openapi/firefighters-api.yaml`; skipping tests skips export. Package-only refactors must preserve HTTP contracts and schema names.
- For API changes, refresh `src/main/openapi/firefighters-api.yaml` from the generated export, then run `npm run generate:api` in `client/`. Commit the snapshot and generated types together; never hand-edit generated declarations. Use `npm run check:api` to check freshness. See the [API workflow](../README.md#api-documentation).

## Consistency checks
Before commit, check consistency of code against ARCHITECTURE.md, CODING.md, REPOSITORY.md. Report inconsistencies, if related to current task, propose a fix, otherwise record task in [BACKLOG.md](docs/BACKLOG.md)

## Design documents
Make an implementation plan for a future. Split into steps, each one verifiable with tests. Identify open questions, make a summary for engineer 
to decide. For an open question, make 2-3 solution suggestions. Write a short concise design, just outline, note unusual properties, and write down
explicit design decisions from discussion. Do not put narrative into the design.
