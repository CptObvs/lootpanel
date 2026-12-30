## ADDED Requirements

### Requirement: Bets within the balance
The casino SHALL only offer bets that the user can pay.

#### Scenario: Few coins
- **WHEN** a user has 30 coins
- **THEN** chips worth more cannot be chosen

### Requirement: Badge for a day
Users SHALL be able to buy a badge from a fixed list that stands next to their name for one day.

#### Scenario: The day is over
- **WHEN** 24 hours have passed
- **THEN** the badge is gone

### Requirement: Acid mine
Users with fewer than 10 coins SHALL be able to earn some in the acid mine, once every 30 minutes. They turn stones over and leave when they like. Acid ends the visit and halves the loot. Every visit SHALL bring at least 5 coins.

#### Scenario: Everything is lost
- **WHEN** a user has no coins left
- **THEN** the casino offers the acid mine

#### Scenario: Acid
- **WHEN** a user turns over a stone with acid
- **THEN** half of the loot remains, but at least 5 coins

#### Scenario: Enough coins
- **WHEN** a user has 10 coins or more
- **THEN** the acid mine stays closed
