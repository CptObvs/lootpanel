## MODIFIED Requirements

### Requirement: Codes are not lost
Codes, for example from Prime Gaming, SHALL stay in the list until the owner marks them as redeemed. The notification about a game SHALL say if its code is still to be redeemed, and the list SHALL link to the page for it at GOG and Legacy Games. The owner SHALL be reminded once of each code that is still open after three days, or after one day at Legacy Games, whose codes expire soon.

#### Scenario: A code arrives
- **WHEN** the bot receives a code for another store
- **THEN** the panel shows the code and where to redeem it

#### Scenario: A forgotten code
- **WHEN** a code is not marked as redeemed after three days
- **THEN** the owner gets one notification that names the game

#### Scenario: A code for Legacy Games
- **WHEN** it is not marked as redeemed after a day
- **THEN** the owner gets one reminder

## ADDED Requirements

### Requirement: Last call
LootPanel SHALL tell the owner once when a free game at Epic or GOG ends within 24 hours and could not be claimed, unless the login has ended.

#### Scenario: The store keeps failing
- **WHEN** a game is still missing on its last day
- **THEN** the owner gets one notification to claim it themselves
