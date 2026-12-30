## MODIFIED Requirements

### Requirement: Free games of all stores
The page of the bots SHALL list the games, and separately the DLCs and extras, that stores give away right now, also for users without a bot, and link GamerPower as the source.

#### Scenario: A free game
- **WHEN** a user opens the list
- **THEN** each game has its store, its end if known and a link to claim it

#### Scenario: Something for a while only
- **WHEN** GamerPower lists a playtest or a beta
- **THEN** it is left out

#### Scenario: The source does not answer
- **WHEN** GamerPower has never answered
- **THEN** the list is hidden and the page works as usual

## ADDED Requirements

### Requirement: Projects are named
The page of a bot SHALL link the open source project that it runs.

#### Scenario: A running bot
- **WHEN** a user opens the page of a bot
- **THEN** its project is linked below its name
