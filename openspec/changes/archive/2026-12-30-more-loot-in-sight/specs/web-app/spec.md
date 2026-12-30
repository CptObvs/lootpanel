## ADDED Requirements

### Requirement: Free games of all stores
The page of the bots SHALL list the games that stores give away right now, also for users without a bot, and link GamerPower as the source.

#### Scenario: A free game
- **WHEN** a user opens the list
- **THEN** each game has its store, its end if known and a link to claim it

#### Scenario: The source does not answer
- **WHEN** GamerPower has never answered
- **THEN** the list is hidden and the page works as usual
