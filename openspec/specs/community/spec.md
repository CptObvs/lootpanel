# community Specification

## Purpose
Make collecting fun for a group of friends who share one server.

## Requirements

### Requirement: Levels that cannot be farmed
Games, drops, points and the daily chest SHALL give experience. Drops and points only count up to a daily limit.

#### Scenario: Many streamers
- **WHEN** a user earns far more points in a day than others
- **THEN** only the first part of that day gives experience

### Requirement: Leaderboard
All users SHALL see names, levels and loot of the others for 30 days and in total, but not their bots.

#### Scenario: Compare
- **WHEN** a user opens the leaderboard
- **THEN** it lists every user who has collected something, sortable by experience, games, drops and points

### Requirement: Chat
All users SHALL share one chat. Messages are deleted after 30 days.

#### Scenario: A new message
- **WHEN** someone writes a message
- **THEN** everyone with the page open sees it at once

### Requirement: Lock of the day
Every day SHALL have one lock with the same code for everyone and seven tries. The code and the results of the others are only shown afterwards.

#### Scenario: Still guessing
- **WHEN** a user has tries left
- **THEN** the API does not contain the code

### Requirement: Experience from games
The lock of the day SHALL give 10 experience, once a day.

#### Scenario: Playing all evening
- **WHEN** a user opens the lock and plays in the casino afterwards
- **THEN** only the lock gives experience

### Requirement: Hidden users
Users SHALL be able to hide from the leaderboard. They still see themselves.

#### Scenario: Hidden
- **WHEN** a user hides
- **THEN** the leaderboard of the others does not contain them
