# Basic setup for a new game

## Game configuration

Mandatory:
- Owner. Account ID, fixed.
- Name (optional). Default name = "Battle with Fire"
- Number of players. Number, 1-6; highest value configurable in spring config
- Number of AI players. Number. 0-6. Min: 0. Max: Number of players - 1
- Game mode:
  - Family
  - Advanced
- Hero mode yes/no
- Randomized roles yes/no

Optional:
- Present roles: for each of roles in [gameplay](../../GAMEPLAY.md) yes/no
  - anticipate additional roles, do not hardcode in columns
  - roleset represented as space-delimtied string, or bitfield

- Victim must reach ambulance
- Hazardous material on/off
- Loose points on injury on/off
- Hot points on/off
- Water cannon requires clear sector on/off
- Changing specialization on/off
- Remove fire/smoke on rescue token placement on/off

## Game config Persistence
- Game configuration is represented as POJO. 
- Number of assigned and remaining player slots in a game must be available for DB query. 
- Optional configuration is persisted as JSON object in blob field; not searchable

## Game status
Game can be in different phases:
- setup: basic setup, the game is not advertised to other players 
- members: other players can see the game, may join
- running: game started
- terminated: the game ended. Terminal state.
- abandoned: the owner, or all players except the owner left the game, or all players voted to abandon the game. Terminal state.

## Interactions
A logged-in user may create a new game
- at most one game per user can be created. 
- with an existing game, the user may choose to 
  - continue, 
  - abandon 
  - restart creation for owned games in setup mode

Within the game setup
- Tabbed panel for setup 
- General tab: basic settings
- Advanced: optional settings
- Abandon - cancels the game
- Reset - will reset anything to defaults

Confirm game creation:
- game enters "members" phase

Members phase panel
- stub only, summarizes game settings.
- will be implemented later.

