# Architecture and coding consistency plan

Status: proposed remediation; no application changes implemented by this document.

## Scope and agreed decisions

This audit compares the server implementation and its tests/API specification with [ARCHITECTURE.md](../../ARCHITECTURE.md), [CODING.md](../../CODING.md), [REPOSITORY.md](../../REPOSITORY.md), and [AGENTS.md](../../../AGENTS.md). Findings describe the implementation inspected during this review; they are not claims about runtime test results.

The developer selected these target conventions and behaviors:

- Controllers and HTTP exception advice belong in `feature.rest`.
- Private media requires authentication, including an authenticated account still awaiting email confirmation.
- The first successful password login issues a remembered-login cookie, even before email confirmation. Signup itself does not establish a session or issue that cookie. The client already performs password login after signup.
- `/auth/me/verify` remains session-only, as an explicit exception to otherwise anonymous-accessible authentication endpoints.
- Pending accounts retain restricted privileges after remembered-login restoration. Confirmation is still required for game APIs.

Everything below is future work. Recording this plan must not change code, configuration, other documentation, generated files, or the Git index. Do not update the backlog or create a commit as part of recording it.

## Findings

### C01 - Feature ownership does not match the package layout

**Guideline:** architecture requires each feature to own its implementation and DAO packages; public API/data structures belong in the feature base package.

**Evidence:** persistence is grouped under [dao](../../../src/main/java/com/firefighters/dao), including auth, profile, and signup records/repositories used by authentication. [ApplicationController](../../../src/main/java/com/firefighters/api/ApplicationController.java), [GamePreviewController](../../../src/main/java/com/firefighters/api/GamePreviewController.java), and [OpenApiConfiguration](../../../src/main/java/com/firefighters/api/OpenApiConfiguration.java) remain in a general `api` package. [WebResourcesConfiguration](../../../src/main/java/com/firefighters/web/spring/WebResourcesConfiguration.java) and [Constants](../../../src/main/java/com/firefighters/util/Constants.java) also sit outside the listed feature ownership model.

**Impact:** a feature change spans technical-layer packages and the intended public/internal boundaries are harder to identify.

**Proposed change:** move persistence into `auth.dao`, application infrastructure into `core`, and preview functionality into `game`, using the ownership map below. Update imports and feature-focused test packages. Keep mappings, table names, repository fragment discovery, and endpoint URLs unchanged.

### C02 - Controller placement is contradictory and differs from the selected target

**Guideline:** architecture currently assigns controllers to both `impl` and `rest`. The agreed target resolves that ambiguity in favor of `rest`.

**Evidence:** all five auth controllers, [AccountExceptionAdvice](../../../src/main/java/com/firefighters/auth/impl/AccountExceptionAdvice.java), and its package-private status helper currently live in `auth.impl`.

**Impact:** there is no single placement rule for new controllers. The existing location followed an earlier explicit developer request, so this is a newly resolved convention rather than an unexplained historical violation.

**Proposed change:** document the selected convention, then move the controllers, HTTP advice, and HTTP-only status helper together to `auth.rest`. Keep service implementations in `auth.impl` and public request/response structures in `auth`.

### C03 - Public API documentation is incomplete

**Guideline:** coding requires concise Javadoc for public APIs/data structures, including purpose, usage links, application errors, and method contracts.

**Evidence:** [AccountManagement](../../../src/main/java/com/firefighters/auth/AccountManagement.java) has a type description but no method Javadoc; its fourteen operations omit return/null semantics and application error conditions. [SessionAuthentication](../../../src/main/java/com/firefighters/auth/SessionAuthentication.java) likewise lacks an operation contract. Public records such as [RegistrationStatus](../../../src/main/java/com/firefighters/auth/RegistrationStatus.java), [ProfileUpdate](../../../src/main/java/com/firefighters/auth/ProfileUpdate.java), and DAO records have missing or incomplete documentation. Controllers generally have OpenAPI summaries but no Javadoc contracts.

**Impact:** consumers must inspect implementations to discover validation rules, state restrictions, side effects, and failures.

**Proposed change:** inventory public contracts and add purpose/consumer links, meaningful component descriptions, return semantics, and application-level exceptions. Document overridden framework callbacks where their application behavior needs explanation; do not restate generic infrastructure exceptions or generate boilerplate for trivial accessors.

### C04 - OpenAPI does not describe most error responses

**Guideline:** controller contracts must document exceptions/status codes; OpenAPI must describe success and error responses.

**Evidence:** the checked-in [OpenAPI snapshot](../../../src/main/openapi/firefighters-api.yaml) contains fifteen operations, thirteen with no documented 4xx/5xx response. For example, profile updates can return validation, credential, authorization, conflict, and cooldown errors while their operation lists only `200`. Login/logout are the exceptions with explicit error responses in `OpenApiConfiguration`.

**Impact:** generated client types and Swagger omit responses already handled by callers or tested over HTTP.

**Proposed change:** build an operation/status/body/header matrix from controllers, advice, security filters, and tests. Declare applicable responses at their generating source, including `Retry-After` where returned. Cover validation/current-password failures, anonymous access, CSRF/authorization rejection, missing resources, conflicts, and cooldowns only on operations that actually produce them. Preserve generic `202` recovery-request behavior; do not document unknown accounts or cooldowns as failures there. Public metadata/preview endpoints need no invented domain failures merely to populate the matrix.

Refresh the schema snapshot and generated client declarations from a successful build after the response documentation is corrected. Do not patch generated declarations manually.

### C05 - Required service-level coverage has gaps

**Guideline:** coding requires service tests, controller success/error tests, and multi-call use-case tests at both levels.

**Evidence:** static inspection found no direct test invocation of eight `AccountManagement` methods:

| Method | Required additional direct service exercise |
| --- | --- |
| `confirmations` | Listing/filtering/order and missing-account behavior. |
| `requestConfirmation` | Issuance, invalid state, missing account, and cooldown. |
| `verifyEmail` | Initial versus changed-email result, invalid/expired code, and persisted failed-attempt state. |
| `profile` | Combined profile result and missing account. |
| `updateProfile` | Title/email/password paths, failures, and atomicity. |
| `confirmEmailChange` | Successful confirmation and pending-change/code failures. |
| `resendEmailChange` | Reissue, cooldown, and absence of a pending change. |
| `cancelEmailChange` | Cancellation, repeated cancellation, and token/outbox cleanup. |

Several behaviors are already covered through [ProfileIntegrationTest](../../../src/test/java/com/firefighters/auth/impl/ProfileIntegrationTest.java) and [AuthenticationIntegrationTest](../../../src/test/java/com/firefighters/auth/spring/AuthenticationIntegrationTest.java). This finding does not mean they have no coverage. The other six service methods have direct calls in tests, although fixture setup alone does not establish complete assertions or failure coverage.

**Proposed change:** create a method-by-method matrix of direct service assertions, HTTP assertions, and use-case sequences across all services. Exercise account operations through the Spring-managed service proxy so transaction and `noRollbackFor` behavior are tested. Add only missing cases; retain existing concurrency, email delivery, cookie, and CSRF tests. Existing public wrappers with no production caller should remain covered while retained, rather than being silently removed by this consistency work.

### C06 - Profile data has avoidable copies and justified projections

**Guideline:** REST/runtime structures should reuse DAO structures instead of custom copies whenever possible.

**Evidence:** [AccountProfile](../../../src/main/java/com/firefighters/dao/profile/AccountProfile.java) stores username/title; [Profile](../../../src/main/java/com/firefighters/auth/Profile.java) copies them into a combined service result; [UserProfile](../../../src/main/java/com/firefighters/auth/UserProfile.java) copies those fields again into the HTTP representation. `DefaultAccountManagement.profile` performs the first mapping and `UserProfile.from` performs the second.

**Impact:** extending persisted profile data requires parallel edits. However, the combined email-confirmation state, resource links, request-only passwords, and sensitive account fields mean these types are not all interchangeable DAO copies.

**Proposed change:** compose the service result with `AccountProfile` rather than duplicating its persisted components. Keep the existing credential-free HTTP projection to preserve the flat JSON shape, hide persistence versions, and attach resource links. Document this boundary as a justified projection. Never return the full credential-bearing `Account` entity or token/outbox records through HTTP just to eliminate a mapping.

### C07 - A non-CRUD account decision lives in a controller

**Guideline:** operations beyond basic CRUD must be encapsulated in a service object.

**Evidence:** [ProfileController.emailChange](../../../src/main/java/com/firefighters/auth/impl/ProfileController.java) loads a full profile, checks whether the account is verified and has a proposed address, and assembles pending-email-change state in the controller.

**Impact:** a service consumer cannot obtain the same decision without repeating the HTTP adapter's account-state logic.

**Proposed change:** add a documented pending-email-change query to `AccountManagement`, returning the existing `EmailChange` structure and reporting absence through `AccountException.Reason.NOT_FOUND`. Move that state check/assembly into the service. Keep HTTP owner enforcement, response headers, status translation, and session operations in their existing adapter responsibilities. Do not add a separate service per endpoint.

### C08 - Written guidelines are incomplete or inconsistent

**Evidence:** [REPOSITORY.md](../../REPOSITORY.md) is empty. Architecture lists `/api/auth/logout` and `/api/auth/signup`, whereas implementation uses `/auth/logout` and `/auth/signup`; it spells the Actuator prefix `/acutator/*`. It also gives both controller destinations, describes all `/auth/*` as anonymous, and does not distinguish pending from confirmed authentication.

**Proposed change:** populate the layout guide with the selected ownership map, correct the paths, and clarify the security matrix. Treat `/actuator/**` as the endpoint namespace, without implying every Actuator endpoint is exposed. Document public routes, verification's session requirement, confirmed-player game access, private-media authentication, and pending remembered sessions. Later align `AGENTS.md`/README descriptions with those decisions; do not change them merely while recording this plan.

### C09 - Pending-account authorization differs from the agreed behavior

**Evidence:** [SecurityConfiguration](../../../src/main/java/com/firefighters/auth/impl/SecurityConfiguration.java) requires `PLAYER` for `/web/private/**`. [AccountRememberMeServices](../../../src/main/java/com/firefighters/auth/spring/AccountRememberMeServices.java) cancels remembered cookies for pending accounts, and [RememberedLoginTransactions.issue](../../../src/main/java/com/firefighters/auth/impl/RememberedLoginTransactions.java) rejects unverified accounts. Existing tests explicitly assert these behaviors.

**Impact:** current implementation and tests must change to meet the developer's selected interpretation of authenticated private access and pre-confirmation remembered login. This is an approved target-behavior change, not a package-only refactor.

**Proposed change:** require authentication rather than `PLAYER` for private media, and permit remembered-cookie issuance following a successful pending-account password login. Remove both verification gates on issuance while preserving account existence, lockout, and credential-generation checks. Restoration must load the current account and retain `ROLE_REGISTRATION`/`REGISTRATION_PENDING` until confirmation. Keep `/api/**` and confirmed-only mutations restricted; keep `/auth/me/verify` session-only. Do not establish a session directly in signup.

## Remediation order and ownership map

Implement later in these ordered, reviewable steps:

1. Resolve guideline contradictions and record the security/ownership decisions in architecture/layout documentation.
2. Change pending-account authorization and remembered login with focused regression tests. Keep this behavior change separate from mechanical package moves.
3. Apply the package map, update imports/component and repository discovery, and align feature-focused tests.
4. Move pending-email-change logic into the existing account service and compose profile service data with its DAO record.
5. Complete Javadoc, the HTTP response matrix/OpenAPI annotations, and the service/REST/use-case coverage matrix; add missing tests.
6. Regenerate API artifacts, verify compatibility, and remove temporary transitional-layout descriptions from guidance once accurate.

| Current owner/type | Target |
| --- | --- |
| `dao.auth`, `dao.profile`, `dao.signup` records/repositories | `auth.dao` |
| `RegistrationEmailQueriesImpl` | `auth.dao.impl`, preserving repository fragment naming/binding |
| Auth controllers, HTTP exception advice, status helper | `auth.rest` |
| Auth public API, HTTP structures | `auth` |
| Account/mail service implementations | Existing `auth.impl` / `auth.impl.mail` |
| Spring Security callbacks/adapters | Existing `auth.spring` |
| `PersistenceConfiguration`, `OpenApiConfiguration`, `WebResourcesConfiguration` | `core.spring` |
| `ApplicationController`, its public metadata structure | `core.rest`, `core` respectively |
| Application-version constant | `core` |
| `GamePreviewController`, its public structure | `game.rest`, `game` respectively |

The application bootstrap can stay at `com.firefighters`; Flyway's Java migration namespace need not move. Application-wide end-to-end tests may remain at the root; move feature-specific tests with their subjects. Creating packages does not require adding otherwise-empty setup/turn implementations.

## Validation and acceptance criteria for future implementation

- Each finding has corresponding source/doc/test changes or a documented, justified exception. Cross-feature consumers use base-package APIs or permitted DAO structures; same-feature internal dependencies are not automatically violations.
- Package-only changes preserve endpoint paths, JSON shapes, database table/column mappings, optimistic locking, account-before-outbox lock order, and SMTP-outside-transaction boundaries.
- Signup still returns its existing response without an authenticated session. The client's subsequent password login issues a pending remembered cookie. A fresh browser session restored from it reports `REGISTRATION_PENDING`, reads private media, and is denied confirmed-player APIs/mutations.
- Anonymous private requests remain rejected. Verification requires a session and valid CSRF header; correct confirmation transitions the account to confirmed privileges. Logout, expired/stolen remembered tokens, lockout, and password reset/change retain their existing revocation protections.
- Update the currently opposing assertions in `WebResourcesIntegrationTest` and `AuthenticationIntegrationTest`. Extend remembered-login/password-recovery tests for pending accounts and credential-reset races.
- Preserve controller status/body/header behavior except the explicitly selected private-media authorization change. Cover relevant success/error paths and direct service sequences; do not fabricate domain errors for static informational endpoints.
- Profile serialization exposes no password hashes, raw codes, token hashes, credential generations, or persistence versions. The existing flat client-facing profile contract stays compatible.
- Every applicable operation's generated OpenAPI documents its actual response statuses, bodies, and headers. Public Java contracts document application failures and meaningful return semantics.
- Run `mvn --batch-mode clean verify` from `server/`. H2 success alone is not proof of PostgreSQL compatibility; validate any affected database-specific behavior against PostgreSQL as well.
- After a successful server build, refresh the checked-in OpenAPI snapshot. From `client/`, run `npm run generate:api`, `npm test`, `npm run build`, and `npm run check:api`; review the resulting schema/type diff for unintended changes.

## Validation of this planning document only

Check relative source/guideline links, table formatting, and whitespace. Do not run application tests, regenerate artifacts, implement remediation, edit other files, or commit as part of recording this plan. No runtime tests were run for this static consistency audit.
