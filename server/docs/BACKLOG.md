# Backlog

## Separate profile updates from account actions

`POST /users/{userid}` currently combines title updates, email-change requests, and password changes. POST is reasonable for this combined operation because email verification and credential changes have side effects; repeating a successful password change with the same current password fails. However, requiring title and email alongside these actions makes the request resemble a resource replacement.

Consider separating the API into:

- `PATCH /users/{userid}` for title updates.
- `POST /users/{userid}/email-change` to request an email change.
- `POST /users/{userid}/password-change` to change the password.

Review the resource and method design before implementation. Preserve owner checks, confirmed-account and CSRF requirements, email confirmation and cooldown behavior, and session revocation after password changes. Update the client, integration tests, API documentation, OpenAPI snapshot, and generated client types together.

## Reconcile architecture route documentation

- Normalize auth routes in `ARCHITECTURE.md` to `/auth/login`, `/auth/logout`, and `/auth/signup`; correct `/actuator/*`.
- Label planned `/games/...` resources separately from implemented endpoints; retain their future authentication requirements.
- Verify documented routes against controllers, security configuration, and exported OpenAPI.

## Replace Java V6 with vendor-specific SQL

- Move account-delete cascade migration to H2/PostgreSQL SQL variants under `db/vendor/{vendor}`; retain the shared V1–V5 history.
- PostgreSQL: replace the known foreign keys. H2: discover generated constraint names through `INFORMATION_SCHEMA` and execute the corresponding DDL in SQL.
- Decide how to support databases where Java V6 is already applied: retain legacy V6 for those installations, or coordinate an explicit history repair after verifying equivalent schemas. Do not silently rewrite applied history.
- Verify fresh installation and V5 upgrade, unchanged account data, cascade deletion, referential integrity, and Flyway validation on both databases.

## Investigate H2 check constraints after a migration connection closes

- Observed with H2 2.4.240: unpooled Flyway migration to V7 followed by a game insert fails in `ConditionInConstantSet` with a closed `SessionLocal` comparator. The V8 upgrade fixture passes using the application's pooled datasource.
- Reproduce independently and check connection-retirement behavior. Evaluate an upstream H2 fix/version change or H2-specific constraint expressions that avoid this issue; keep applied migrations intact.
