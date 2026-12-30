## ADDED Requirements

### Requirement: One switch per bot
Every bot SHALL have one switch that shows whether it is on, and its status in words next to it.

#### Scenario: Waiting for drops
- **WHEN** a bot is stopped only until there are drops
- **THEN** its switch is on and its status says what it waits for

#### Scenario: A bot needs its user
- **WHEN** a running bot needs a login
- **THEN** its status says so and it is listed first

### Requirement: Removing can be undone
Removing a streamer or a game SHALL be possible without a question, and SHALL offer to undo it.

#### Scenario: The wrong game
- **WHEN** a user removes a game and chooses undo
- **THEN** the game is back in its place, and other changes made meanwhile are kept
