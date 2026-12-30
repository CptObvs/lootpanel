## ADDED Requirements

### Requirement: Duels
Users SHALL be able to challenge each other to a treasure hunt or a bot heist. They play in turns, also when they are not online at the same time. Nobody SHALL be able to learn more than the game shows them.

#### Scenario: A hidden chest
- **WHEN** a treasure hunt is not over
- **THEN** the API does not tell where chests are left

#### Scenario: Both have sent their bots
- **WHEN** only one player of a heist has chosen
- **THEN** the other one learns that, but not what was chosen

#### Scenario: No answer
- **WHEN** nobody moves for three days
- **THEN** the player whose turn it is loses, or the duel is cancelled if the opponent never played

### Requirement: Lock of the day
Every day SHALL have one lock with the same code for everyone and seven tries. The code and the results of the others are only shown afterwards.

#### Scenario: Still guessing
- **WHEN** a user has tries left
- **THEN** the API does not contain the code

### Requirement: Experience from games
Games SHALL give at most 30 experience a day, and only once a day for each game and opponent.

#### Scenario: Playing all evening
- **WHEN** two users finish the same game twice on one day
- **THEN** only the first one counts

### Requirement: Hidden users
Users SHALL be able to hide from the leaderboard. They still see themselves.

#### Scenario: Hidden
- **WHEN** a user hides
- **THEN** the leaderboard of the others does not contain them
