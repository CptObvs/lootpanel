## ADDED Requirements

### Requirement: Split a pair
Users SHALL be able to split two cards of equal value once, for a second bet. Each hand is played and paid on its own.

#### Scenario: Two hands
- **WHEN** a user splits
- **THEN** both hands get another card, and the first one is played first

### Requirement: Shared pot
A part of every lost blackjack bet SHALL go into a pot. A blackjack among at least two players SHALL pay it out to everybody in the round, by their bets.

#### Scenario: Somebody has a blackjack
- **WHEN** one of several players has a blackjack
- **THEN** all of them get their share, and the pot is empty

#### Scenario: Playing alone
- **WHEN** a user has a blackjack and plays alone
- **THEN** the pot stays

## RENAMED Requirements

- FROM: `### Requirement: Reactions at the roulette table`
- TO: `### Requirement: Reactions at the tables`

## MODIFIED Requirements

### Requirement: Reactions at the tables
At both tables, users SHALL be able to show the others one of a few pictures. Nothing of it is saved.

#### Scenario: A heart
- **WHEN** a user sends a heart
- **THEN** everybody at the table sees it with their name for a moment

### Requirement: Bets within the balance
The casino SHALL only offer bets that the user can pay, up to 5,000 coins.

#### Scenario: Few coins
- **WHEN** a user has 30 coins
- **THEN** chips worth more cannot be chosen
