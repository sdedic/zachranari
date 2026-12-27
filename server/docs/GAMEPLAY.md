# Introduction

This is an implementation of the cooperative board game [Záchranáři: Boj s ohněm](https://mindok.cz/hra/zachranari-boj-s-ohnem/), for one to six players. Players win or lose together. The application also intends to support AI players; AI behavior is an application feature, not a rulebook mechanic.

This reference summarizes the [Czech rulebook](https://www.ihrysko.sk/files/product_pdf/Zachranari.pdf). Page references use its printed page numbers, which match the PDF page numbers. English role names below are descriptive translations; Czech names identify the corresponding cards.

**Family mode** supplies the baseline rules. **Advanced mode** inherits them except where an explicit change is described. Specialist cards, vehicles, hazardous materials, and hot spots are advanced features. Detailed setup coordinates and the optional variants on page 11 are outside this reference.

## Difficulty presets

The application separates game mode from difficulty: `FAMILY` is family mode, while `REGULAR` is the rulebook's advanced mode. Difficulty is `FAMILY`, `BASIC`, `ADVANCED`, or `HERO`; Family mode defaults to `FAMILY` and Regular mode to `BASIC`; application difficulty `ADVANCED` means the manual's middle difficulty, not the game mode. See rulebook page 7 and the agreed [setup principles](features/setup/PRINCIPLES.md#difficulty-presets).

Preparation presets apply before explicit user overrides in either mode. The application adds a `FAMILY` difficulty with zero preparation counts; Regular-mode customizers may select it while keeping Regular gameplay rules:

| Difficulty | Initial explosions | Hazardous materials | Extra difficulty hot spots | Reserve hot spots |
| --- | --- | --- | --- | --- |
| `FAMILY` | 0 | 0 | 0 (explicit combined count) | 0 |
| `BASIC` | 3 | 3 | 0 | 6 |
| `ADVANCED` | 3 | 4 | 3 | 6 |
| `HERO` | 4 | 5 | 3 | 12 |

Each initial explosion adds a hot spot. The `FAMILY` preset explicitly sets the combined additional `hotspotCount` to zero, including in Regular mode. For the other presets, add the difficulty hot spots above and, in Regular mode, a separate firefighter-count contribution: 1–2 firefighters → 0, 3 → 2, 4–8 → 3. Count firefighters, not human/AI players. The application exposes their combined contribution as nullable `options.setup.hotspotCount`: null calculates difficulty plus firefighter contributions, while a non-null value replaces that combined count, including an explicit zero. Explosion markers are added separately. Reserve hot spots are kept aside for later placement. For example, Regular Basic with five firefighters starts with 6 hot spots (3 from explosions + 3 from firefighter count), with 6 more in reserve.

Family defaults disable hazardous materials and hot spots and set initial explosions and all hot-spot counts to zero. Disabled hazards/hot spots suppress their preparation effects. In both modes, explicit overrides take precedence over difficulty defaults, then mode defaults; mode/difficulty changes retain overrides, while reset clears them. The application allows 1–8 firefighters independently of player capacity; support for 7–8 firefighters extends the tabletop rules.

## Roles available

In family mode, every firefighter has **4 action points (AP)** per turn and no specialization. In advanced mode, each firefighter receives a specialization, chosen or randomly assigned. A player may control multiple firefighters by agreement; each firefighter still takes its own turn. See rulebook pages 7 and 9.

| Advanced role | AP per turn | Ability and restrictions |
| --- | --- | --- |
| Generalist (*Univerzál*) | 5 | No additional ability. |
| Medic (*Zdravotník*) | 4 | Treat a victim on the same square for 1 AP. Extinguishing smoke or fire costs twice the normal amount. |
| Incident commander (*Velitel zásahu*) | 4 + 2 command-only | Spend AP to make another firefighter move or operate a door. Pay that action's movement/door cost, without an extra command fee. Carrying and escorting remain possible under their normal restrictions. At most 1 AP per turn may be spent commanding the foam-equipped firefighter. |
| Thermal-imaging firefighter (*Hasič vybavený termovizí*) | 4 | Reveal any face-down rescue token anywhere on the board for 1 AP. |
| Foam-equipped firefighter (*Hasič vybavený PHP*) | 3 + 3 extinguishing-only | The bonus AP can only extinguish smoke/fire using the ordinary extinguishing rules. |
| Hazardous-materials technician (*Technik chemické služby*) | 4 | Remove a hazardous-material token from the firefighter's square directly to the removed/rescued area for 2 AP, without carrying it outside. This does not rescue a person. |
| Rescue specialist (*Specialista na vyprošťování*) | 4 + 3 movement-only | Add wall damage for 1 AP instead of 2. Extinguishing smoke/fire costs twice the normal amount. |
| Driver/operator (*Strojník*) | 4 | Use the engine's water cannon for 2 AP instead of 4. May reroll either or both targeting dice, deciding about the second die after rerolling the first; a rerolled die's new result must be used. |

Command-only, extinguishing-only, and movement-only bonus AP cannot be saved for later turns. They do not become general-purpose AP.

**Changing specialization:** the firefighter must begin its turn on either square occupied by the fire engine. As the first action, spend 2 AP and exchange the current card for an unused specialization. The new card immediately determines this turn's AP allowance, reduced by the switching cost. See page 9.

### Specialist metadata

The application stores the common numeric differences in `game-defaults.yaml` under `firefighters.gameplay.specialists`, using the stable IDs above. `SpecialistCatalog.get(id)` returns one immutable `Specialist` record; `all()` returns a read-only list sorted by ID.

| Field | Meaning |
| --- | --- |
| `id` | Stable identity and key for translated names/descriptions. |
| `generalAp` | Normal general-purpose AP allowance; positive. |
| `bonusAp` | Additional non-savable AP; zero by default. Specialist code determines eligible uses. |
| `extinguishingMultiplier` | Ordinary smoke/fire extinguishing multiplier, excluding the cannon; defaults to 1. |
| `demolitionAp` | Optional demolition cost override; null inherits the standard action cost. |
| `cannonAp` | Optional water-cannon cost override; null inherits the standard action cost. |

The shipped numbers match the role table. Metadata can be overridden through Spring configuration, including `game-defaults-{profile}.yaml`; it is not editable per game. Special actions, command-target exceptions, and the driver's reroll procedure remain in code. No declarative action sets or command-limit metadata are modeled.

## Actions available

During the action phase, actions can be repeated and performed in any order while sufficient eligible AP remain. A firefighter can stop taking actions or take none; the remaining turn phases still occur. Up to **4 unused general-purpose AP** can be saved for the next turn. Family-mode firefighters can therefore have up to 8 AP available. Specialist AP allowances and bonuses are described above. See page 4.

### Baseline actions

Costs are per action or per square entered, before specialist modifiers.

| Action | AP | Conditions/result |
| --- | --- | --- |
| Move to a square without fire | 1 | Destination must be reachable across an unblocked orthogonal edge. Smoke does not increase movement cost. |
| Enter a burning square | 2 | Only when not transporting a victim or hazardous material; the firefighter may pass through but may not finish movement there. |
| Carry a victim one square | 2 | Destination must not contain fire. |
| Open or close a door | 1 | Operate a door on an edge of the firefighter's current square. |
| Remove smoke | 1 | Target the current square or an accessible adjacent square. |
| Reduce fire to smoke | 1 | Same targeting restriction. |
| Remove fire completely | 2 | Same targeting restriction. |
| Damage a wall | 2 | Add one damage cube to a wall bordering the current square; two cubes destroy that wall segment. |

### Advanced and automatic actions

| Action | AP | Conditions/result |
| --- | --- | --- |
| Carry hazardous material one square | 2 | Same transport restrictions as carrying a victim; remove it from play when brought outside. |
| Escort a treated victim | Normal movement cost | No carrying surcharge, but the victim cannot enter fire. |
| Move either vehicle to the next station | 2 | See vehicle-specific driver and passenger rules below. |
| Fire the water cannon | 4 | Requires the engine and a valid target quadrant; the driver/operator pays 2. |
| Treat a victim | 1 | Medic only; same square. |
| Reveal a distant rescue token | 1 | Thermal-imaging firefighter only; any square. |
| Dispose of hazardous material in place | 2 | Hazardous-materials technician only; same square. |
| Command another firefighter | Cost of the ordered action | Incident commander only; movement or door operation only. |
| Change specialization | 2 | First action at the engine, as described above. |

Revealing a rescue token when entering its square costs no extra AP. Remove revealed false alarms; they do not count as rescued people. Vehicle boarding, disembarking, and ambulance loading are also free. Removing a hazard outside does not require the ambulance. See pages 4 and 8-10.

## Restrictions on movement and actions

- Movement and ordinary extinguishing use orthogonal adjacency, never diagonals. Walls that are not destroyed and closed doors block adjacency. A firefighter can still act on the bordering wall or door itself.
- A firefighter may carry only one victim. Any number of firefighters may occupy the same square.
- Victims cannot be carried through fire. A treated victim cannot enter fire either; treatment does not confer fire protection.
- When victim treatment is enabled, any firefighter can escort one treated victim, and can additionally carry one other victim at the normal carrying cost. A treated victim has no independent turn.
- A firefighter may carry only one hazardous-material token and cannot transport hazardous material together with a victim.
- Medic and rescue-specialist extinguishing costs are 2 AP to remove smoke, 2 AP to reduce fire to smoke, and 4 AP to remove fire completely. Their modifier concerns ordinary extinguishing, not vehicle operation.
- Ordinary extinguishing cannot target through a closed door or an undestroyed wall. The water cannon has its own targeting rules, but its splash also respects blocked adjacency.
- Specialist commands do not bypass movement, transport, or door restrictions. A commander spends its own AP; this does not start another firefighter's full turn.

See pages 2, 4, and 8-10.

## Board characteristics: squares, doors, and walls

Both sides of the board represent a building. The interior has **6 rows by 8 columns**, addressed using the red six-sided die and black eight-sided die. Numbered exterior squares and the four corner squares are also playable space. Vehicle stations are outside; quadrant boundaries identify water-cannon target areas, not movement barriers. See pages 1-2 and 8.

| Board element | State and effect |
| --- | --- |
| Square | Can contain smoke or fire, rescue tokens, firefighters, and advanced markers as applicable. A smoke/fire token represents one of those two states, not both. |
| Open edge | Allows orthogonal movement and fire propagation. |
| Door | Open or closed; opening/closing costs 1 AP from either bordering square. Closed doors block movement and fire propagation. |
| Destroyed door | Remove the door token permanently; the doorway remains traversable. Destruction does not consume wall-damage cubes. |
| Wall segment | Zero damage: intact; one cube: damaged but still blocking; two cubes: destroyed and no longer blocking movement or fire. |
| Hot spot (advanced) | Persistent square marker that can cause additional fire-advance rolls. Cannot be extinguished or removed; at most one per square. |

An explosion damages a blocking wall or destroys a blocking closed door, but stops in that direction at that obstacle. Open doors do not stop the blast and are destroyed when it passes through. Fire ignition through open doorways can also destroy those doors. Destroyed walls/doorways behave as open edges. See pages 5-6 and 10.

## Vehicles

Vehicles are used only in advanced mode. The **fire engine** and **ambulance** each occupy two squares at a designated exterior station. They move between their own stations around the building; they never enter or stop on intermediate squares. See page 8.

### Movement and passengers

- Each move to the next station around a corner costs 2 AP, in either direction. Reaching the opposite side requires two moves and 4 AP; orientation does not matter.
- Moving the engine requires the active firefighter to start on one of its two squares and accompany the engine as driver.
- A firefighter anywhere can call the ambulance by radio and pay its movement cost; a firefighter driver is unnecessary.
- Either vehicle can carry any number of firefighters who start on its occupied squares. Riding is optional except for the engine's driver. At arrival, each passenger chooses either square of the new station.
- Boarding and disembarking cost no AP. Vehicles are unaffected by exterior fire; firefighters and waiting victims are not protected by a vehicle's presence.

### Ambulance and rescue

In **family mode**, carrying a victim onto any exterior square immediately rescues it. In **advanced mode**, a victim must reach either square currently occupied by the ambulance. A victim waiting at a station is also rescued if the ambulance arrives there. Loading costs no AP. A victim outside but not yet collected remains at risk.

### Engine water cannon

The operator must stand on either engine square. Only the quadrant adjacent to the engine's station can be targeted, and that quadrant must contain **no firefighters**. Pay 4 AP, or 2 AP as the driver/operator specialist.

Roll both coordinate dice. Turn any die whose coordinate falls outside the target quadrant to its opposite face. The driver/operator's optional rerolls use the new results for targeting. Remove smoke/fire at the resulting target square and its accessible orthogonal neighbors. Splash can extend beyond the quadrant but not through a blocking wall or closed door. It has no effect on victims, firefighters, hot spots, or hazardous materials.

## Victory and loss conditions

These are shared team outcomes in both modes. Resolve an ending as soon as its condition is reached; do not wait for the remaining player turns. See page 6.

| Outcome | Trigger |
| --- | --- |
| Victory | Rescue at least **7 actual victims**, using the mode's rescue destination. |
| Defeat: casualties | **4 actual victims** have died. False alarms never count as casualties or rescues. |
| Defeat: collapse | The **24th damage cube** is placed on the board, whether caused by deliberate demolition or an explosion. |

On collapse, remaining rescue tokens on the board are lost and firefighters still inside are killed. The rulebook permits optional continuation after achieving seven rescues to try for more; that is not necessary for victory.

An injured firefighter is normally relocated and can act next turn; injury alone is not team defeat. Running out of smoke/fire tokens is **not** another loss condition: page 11 says to stop adding those tokens but continue applying explosion damage.

## Individual player turn sequence

Each firefighter's turn has three phases. Fire and rescue-token replenishment happen after **every turn**, including a turn in which the player performs no actions. See pages 4-6 and 10.

### 1. Perform actions

Use the firefighter's normal AP, any previously saved AP, and eligible specialist bonuses. Optionally change specialization first if eligible. Perform legal actions, saving no more than four unused general-purpose AP for the next turn; unused restricted bonuses expire. Check immediate rescue, loss, and collapse outcomes as they occur.

### 2. Advance fire and resolve consequences

Roll both dice to select an interior square, then apply its state:

| Target state | Result |
| --- | --- |
| Empty | Add smoke; if adjacent to fire through an open connection, add fire instead. |
| Smoke | Replace it with fire. |
| Fire | Resolve an explosion. |

**Explosion:** resolve each of the four directions independently. An open neighboring square receives fire; smoke becomes fire. Existing fire carries the blast farther in the same straight direction until it reaches a square that can ignite or a blocking obstacle. A blocking wall takes one damage; a closed door is destroyed without a damage cube. The blast stops at that square/obstacle; it does not continue through a wall just destroyed by that blast. Previously destroyed walls and open doorways do not block it. See page 5.

**Family resolution:** resolve the initial explosion, then repeatedly turn all smoke connected to adjacent fire into fire until no further smoke ignites. Resolve firefighter injuries and victim losses, including victims being carried. False alarms do not increase the casualty count. See page 6.

**Advanced resolution order:** page 10 explicitly orders these effects:

1. Apply the fire-advance roll.
2. Resolve its explosion, if any.
3. Resolve smoke ignition.
4. Resolve hazardous-material explosions on burning hazard squares. Choose the order when several occur. Remove each exploded hazard and add a hot spot there if a reserve marker is available.
5. Resolve hot-spot flare-ups: if the fire-advance target has a hot spot, make another fire-advance roll and repeat the process. A chain can contain multiple extra rolls. After resolving the chain, add a hot spot to the final flare-up target if a reserve marker remains; do not place more than one per square.
6. Resolve injured firefighters and dead victims, including both revealed and face-down rescue tokens.

Hot spots are not fire: suppressing fire does not remove them. If reserve hot-spot markers run out, existing ones remain effective but no new markers are added.

**Injury:** in family mode, move the firefighter to the nearest ambulance station measured in a straight line; choose if tied. In advanced mode, move it to either square occupied by the actual ambulance. The firefighter loses saved AP and resumes normal participation on its next turn. A carried victim caught in the fire dies. See pages 6 and 10.

**Exterior fire:** can injure firefighters and, in advanced mode, kill victims awaiting ambulance collection; it does not damage vehicles. Remove it at the cleanup boundary discussed under game rounds below.

### 3. Replenish rescue tokens

Restore the number of rescue tokens on the playable board toward **three**, using face-down tokens from the supply. Tokens in the rescued/lost areas do not count. Real victims still being carried or waiting for the ambulance remain in play. See pages 6 and 10.

- **Family:** roll a square for each token. If another rescue token is already there, reroll. Otherwise remove any smoke/fire there before placing the new token. If a firefighter is there, the token can immediately be revealed; a false alarm is discarded and replaced with another placement.
- **Advanced:** the destination must contain no smoke, fire, other rescue token, or firefighter. If the rolled square is invalid, follow the directional arrows in the **page 10 placement diagram** until an eligible square is found. If traversal loops without finding one, reroll. Do not clear fire or choose an arbitrary empty square as a substitute for that procedure. A hot spot alone is not listed as a placement blocker.

After replenishment, pass play to the next firefighter clockwise.

## Individual game round sequence

The rulebook defines a repeating sequence of player turns, rather than a separate global round phase (pages 4 and 6):

1. Agree on the starting player; the youngest starts if there is no agreement.
2. That player's firefighter completes all three turn phases.
3. Each subsequent firefighter clockwise completes the same three phases.
4. When play returns to the first firefighter, repeat until an immediate ending occurs.

For application terminology, a **round** can describe one full rotation through that order. This label does not add a separate action refresh, fire roll, replenishment phase, or scoring phase. AP allowances renew on the corresponding firefighter's turn, not simultaneously for everyone.

**Unresolved source wording:** page 10 says exterior fire disappears at the end of a *kolo* (round), but does not define whether that means the current player's turn or a complete rotation; elsewhere the sequence is described using *tah* (turn). The source establishes that exterior fire is temporary and resolves its casualties, but does not unambiguously locate cleanup within a full-rotation model. Choose and document that timing before implementing it; this reference does not silently introduce an extra global phase or assert a house rule.
