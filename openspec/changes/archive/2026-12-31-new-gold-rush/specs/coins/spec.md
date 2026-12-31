## REMOVED Requirements

### Requirement: Acid mine
**Reason**: One small game is enough. Gold Rush brings coins to those who have lost everything.
**Migration**: None.

## ADDED Requirements

### Requirement: Keys linked to their game
Whoever types in a key SHALL be able to search for the game at Steam and GOG and choose it. The shop SHALL then show its picture, its store and a link to its page. Any other name SHALL be possible without a link. Only pages of games at these stores can be linked.

#### Scenario: A game is chosen
- **WHEN** a user types “warbreeds” and chooses the game at GOG
- **THEN** the shop links the key to that page

#### Scenario: Another link
- **WHEN** a request contains any other address
- **THEN** it is refused

#### Scenario: A store does not answer
- **WHEN** the search fails
- **THEN** the key can be offered without a link

### Requirement: Reactions at the roulette table
While the numbers roll, users SHALL be able to show the others one of a few pictures. Nothing of it is saved.

#### Scenario: A heart
- **WHEN** a user sends a heart
- **THEN** everybody at the table sees it with their name for a moment
