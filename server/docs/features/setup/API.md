# Game API

## Access

- All `/games` resources require a confirmed authenticated account. Anonymous callers receive `401`; pending accounts receive `403`.
- `POST /games` also requires the current `XSRF-TOKEN` cookie value in `X-XSRF-TOKEN`. `GET /auth/me` initializes the cookie; login can rotate it.
- Owners can read their games in every retained phase. Other confirmed users can read full setup and summaries, and discover games, in `advertised`, `running`, `terminated`, and `abandoned` phases. Abandoned games need not have been advertised previously.
- Private `setup` games are owner-only. Authentication determines requester/owner identity; no request field selects the acting account.

## Resources

| Request | Success | Representation |
| --- | --- | --- |
| `POST /games` | `201`, required `Location: /games/{id}` | `GameSummary`; optional `GameSettings` request body |
| `GET /games/current` | `303`, required `Location: /games/{id}` | Empty body; follow Location with GET; absent current game returns `404` |
| `GET /games/{id}` | `200` | Flat `GameSummary` |
| `GET /games/{id}/setup` | `200` | `GameSetup`: `{version, core, options}` |
| `GET /games` | `200` | `{content: GameSummary[], offset, size, totalElements}` |
| `GET /games/options/defaults?mode=REGULAR&level=BASIC` | `200` | Resolved `GameConfig`: `{core, options}` |
| `GET /games/options/specialists` | `200` | ID-sorted specialist definitions, independent of selected defaults |

- Create with an empty body to use configured defaults. A supplied body must include `players`, `humans`, `aiCount`, `aiPolicy`, `firefighters`, `mode`, and `randomRoles`. Creation ignores supplied `humans` and sets it to one. Null/blank `name` uses the default; omitted/null `difficulty` uses the selected mode's configured default. Rule overrides start empty.
- `GameSummary` contains identity, lowercase phase, timestamps, flat base settings, and available human places. It excludes overrides and storage internals. `aiCount` is the configured count/minimum, not current AI occupancy.
- Full setup contains saved overrides. Null option leaves inherit defaults; explicit false, zero, and empty role lists are retained. The version is the aggregate concurrency version, not a JSON storage version. Defaults return resolved options without changing saved setup.
- Defaults require uppercase `mode` (`FAMILY` or `REGULAR`); optional uppercase `level` (`FAMILY`, `BASIC`, `ADVANCED`, `HERO`) defaults to the mode's configured difficulty. Selection IDs remain in `options.setup.roles`; specialist metadata is separate.
- Setup editing, restart, advertisement/retraction, abandonment, and membership HTTP operations are not implemented in this milestone.

## Listing

Query enum schemas reuse named `GameMode`, `Difficulty`, and `GamePhase` definitions; `AiPolicy` is shared by settings/summaries. Sort choices use named `GameSortField` and `SortDirection` REST schemas. Nullable configuration difficulty uses a reference-or-null union without making query difficulty nullable.

Filters combine with AND after visibility checks. Counts use the same predicates as content. No snapshot is retained across requests; concurrent collection changes can shift offsets and totals.

| Parameter | Default | Meaning |
| --- | --- | --- |
| `offset` | `0` | Nonnegative, zero-based first result index; any index is accepted independently of size |
| `size` | `20` | Result limit, 1–100 inclusive |
| `sort` | `createdAt` | One flat summary field from the list below |
| `direction` | `desc` | `asc` or `desc`; case-insensitive |
| `phase` | Any visible phase | Exact lowercase lifecycle phase |
| `ownerId` | Any visible owner | Exact username; cannot widen visibility |
| `mode` | Either mode | `FAMILY` or `REGULAR` |
| `difficulty` | Any preset | `FAMILY`, `BASIC`, `ADVANCED`, or `HERO` |
| `name` | Any name | Case-insensitive literal substring; `%`, `_`, and backslash are treated literally |
| `minAvailable` | Any capacity | Inclusive, nonnegative minimum additional human places |

- Sort fields: `id`, `ownerId`, `phase`, `createdAt`, `updatedAt`, `name`, `players`, `humans`, `aiCount`, `aiPolicy`, `firefighters`, `mode`, `difficulty`, `randomRoles`, `available`.
- Equal sorting keys use ascending `id`, unless sorting by `id` itself. Empty results and offsets beyond the result count return `200` with empty content and the matching total.

Example: `GET /games?offset=1&size=20&sort=name&direction=asc&phase=advertised&minAvailable=1`.

## Errors and recovery

Game service/binding errors use `{code, message, issues}` plus optional `data`. Each issue is a `DataFieldMessage` with a stable code and field path. Use codes for translations and the message as a fallback; optional issue parameters/locale can be null. Security-filter error bodies are unspecified.

| Status / code | Client action |
| --- | --- |
| `400 game.invalidInput` | Correct malformed JSON or the query field named in `issues`; query issue codes include `required`, `typeMismatch`, and `invalidValue` |
| `400 game.invalidSettings` | Correct the configuration fields named in `issues`, such as `core.players`; use server validation codes rather than parsing message text |
| `401` | Sign in, then retry with the authenticated session |
| `403` | Confirm a pending account, supply a valid CSRF token for creation, or use the owner account for private setup; service ownership failures use `game.forbidden` |
| `404 game.noActiveGame` | `GET /games/current` found no active owned game; POST a new game when requested by the user |
| `404 game.notFound` | The requested game does not exist; refresh the selection |
| `409 game.activeOwnership` | Continue with the existing `GameSummary` supplied in `data`; do not retry creating another active game |

The [OpenAPI snapshot](../../../src/main/openapi/firefighters-api.yaml) supplies exact schemas. Refresh it and generated client declarations together using the [API workflow](../../../../README.md#api-documentation).
