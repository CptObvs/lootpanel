# bots Specification

## Purpose
Create, start, stop and watch the bots of a user, and keep them running without help.

## Requirements

### Requirement: Bots belong to their user
Every bot SHALL belong to one user. Only the owner and admins SHALL see and control it, and only the owner SHALL open its web UI.

#### Scenario: An admin opens the web UI of someone else's bot
- **WHEN** an admin requests the web UI of a bot of another user
- **THEN** the request is refused

### Requirement: Limits per user
Admins SHALL set how many bots a user may have, as a rule for everyone or for one user. Admins themselves have no limit.

#### Scenario: The limit is reached
- **WHEN** a user with all allowed bots creates another one
- **THEN** the request is refused and nothing is created

### Requirement: Failed bots start again
A bot that keeps crashing, does not respond for ten minutes or lost its container SHALL be started again after 1, 5, 15, 60 and 180 minutes. After that it stays stopped and its owner is notified.

#### Scenario: A bot recovers
- **WHEN** a restarted bot runs for an hour without trouble
- **THEN** the next failure starts again with the shortest wait

#### Scenario: The owner gives up
- **WHEN** the owner stops a bot that waits for its next attempt
- **THEN** no further attempt follows

### Requirement: Forgotten bots stop
A bot SHALL stop by itself after the runtime that admins set, 30 days by default. Its owner can extend it. Restarting does not extend it.

#### Scenario: The runtime ends
- **WHEN** the runtime of a running bot is over
- **THEN** the bot stops and keeps its logins and data

### Requirement: Changes apply at the next start
Settings that a running bot cannot take over SHALL be marked until it is restarted.

#### Scenario: Settings of a running bot change
- **WHEN** the owner saves other settings
- **THEN** the panel shows that a restart is needed

### Requirement: Live view
The state of the bots and the console SHALL update without reloading the page.

#### Scenario: A bot stops
- **WHEN** a bot stops while its page is open
- **THEN** the page shows it by itself
