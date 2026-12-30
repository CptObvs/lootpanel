## ADDED Requirements

### Requirement: Free games on Steam
The Steam bot SHALL add games, and separately DLCs, that are free to keep for a limited time to the library if its owner has turned this on. Games that are only free to play for some days are left out.

#### Scenario: Off by default
- **WHEN** a Steam bot is new
- **THEN** it adds nothing to the library

#### Scenario: Steam refuses
- **WHEN** adding a game fails
- **THEN** the bot tries it again after six hours at the earliest

### Requirement: Status text
Owners SHALL be able to choose a text that friends see instead of the game.

#### Scenario: Empty
- **WHEN** there is no text
- **THEN** friends see the game
