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
