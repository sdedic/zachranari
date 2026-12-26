# Game setup design mocks

Open [the comparison index](index.html) directly in a browser. Each variant is a standalone offline HTML file with embedded styles, scripts, and contour graphics; no build, server, fonts, or external assets are needed.

- [A — Compact panel](compact/index.html): a centered profile-width editor with horizontal tabs and an anchored action footer.
- [B — Mission briefing](briefing/index.html): the client’s introduction/form split with a prominent dispatch summary.
- [C — Command workspace](workspace/index.html): a regular client section with local vertical tabs and settings cards; no fixed application rail.

**Selected direction: [C — Command workspace](workspace/index.html).** Keep A and B as design alternatives for reference.

All three use the same local interactions and the agreed [principles](../PRINCIPLES.md) and [configuration design](../DESIGN.md). They simulate a signed-in owner, one current human, a six-player maximum, and a five-firefighter default. Configured AI is distinct from available human places. Specialist abilities are read-only; the sufficient/unique specialist rule is previewed as the proposed baseline. These files are design artifacts, not production components or an implemented API.

## Client visual style

Colors, panel treatment, amber primary buttons, input styling, focus outlines, plus-mark branding, and topographic contours follow [the client stylesheet](../../../../../client/src/style.css), [site header](../../../../../client/src/components/SiteHeader.tsx), and [terrain graphic](../../../../../client/src/components/Terrain.tsx). The mocks declare the client’s DM Sans / Space Grotesk font families with system fallbacks, without importing remote fonts. Layouts also follow the client’s inset 1600px shell, header/footer alignment, 7vw desktop gutters, wrapping mobile navigation, and form/card spacing. A uses the 720px profile-editor width, B follows the public introduction/form split, and C keeps its section navigation inside the content area.

## Review flows

1. Start with defaults; change player count, AI policy/count, mode, and difficulty. Check available human places and preparation effects.
2. Switch to Advanced. Select roles and set nullable rule overrides. Blank/Default inherits; Off and zero remain explicit through mode/difficulty changes.
3. Create/save; reload to see saved settings. Local storage is separate per concept. If browser storage is blocked, the mock falls back to in-memory state and reports that reload will lose changes.
4. Reset changes only the local draft. Discard local changes returns to the saved setup. Restart, available through the existing-game scenario, saves defaults to the same simulated game.
5. Save → advertise → overview → retract → edit → save → advertise → abandon → create another game. Advertised and terminal games do not expose editable forms.
6. Use **Explore states** for existing-game choices, advertised/terminal summaries, connection loss, stale saves, and expired sessions. Failure scenarios affect the next save; drafts remain intact.
7. On tabs, use arrows or Home/End. Review visible focus, associated error messages, dialog cancel/confirm behavior, and mobile layouts. Unsaved navigation prompts use the browser's native confirmation.

Joining, invitations, game start, snapshotting effective options, and gameplay remain deferred. No real network requests are made and no backend data is modified.
