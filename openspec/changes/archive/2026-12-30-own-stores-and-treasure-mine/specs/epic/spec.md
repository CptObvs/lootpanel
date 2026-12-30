## ADDED Requirements

### Requirement: More than the weekly games
Users SHALL be able to add the free games for phones and all games at 100% off. Both are off at first, and a refused one sends no message.

#### Scenario: A discount
- **WHEN** a user has turned on discounts and a publisher gives a game away
- **THEN** LootPanel claims it, but no DLCs

### Requirement: Editions
LootPanel SHALL treat an edition as owned only if the user has everything in it.

#### Scenario: Only the game is there
- **WHEN** an edition is free and the user has the game without the extras
- **THEN** LootPanel tries to claim the edition
