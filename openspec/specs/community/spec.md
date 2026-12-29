# community Specification

## Purpose
Make collecting fun for a group of friends who share one server.

## Requirements

### Requirement: Levels that cannot be farmed
Games, drops, points and the daily chest SHALL give experience. Drops and points only count up to a daily limit. Drops that the points bot claims along the way are not recorded and do not count.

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
