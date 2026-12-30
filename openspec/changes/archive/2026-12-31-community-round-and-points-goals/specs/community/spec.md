## MODIFIED Requirements

### Requirement: Levels that cannot be farmed
Games, drops, points, the daily chest, the lock and being there SHALL give experience. All of them SHALL only count up to a daily limit.

#### Scenario: Many streamers
- **WHEN** a user earns far more points in a day than others
- **THEN** only the first part of that day gives experience

#### Scenario: The first day of a games bot
- **WHEN** a new bot claims the games of the last months at once
- **THEN** three of them give experience

### Requirement: Experience from games
The lock of the day SHALL give 20 experience, once a day.

#### Scenario: Playing all evening
- **WHEN** a user opens the lock and plays in the casino afterwards
- **THEN** only the lock gives experience

## ADDED Requirements

### Requirement: Experience for being there
Having the page open SHALL give a little experience, up to 10 a day, but no coins.

#### Scenario: Open all day
- **WHEN** the page is open for hours
- **THEN** the user gets 10 experience for that day

### Requirement: Goals that explain themselves
Every goal SHALL say what to do next and how far the user is. A help page SHALL explain what gives experience.

#### Scenario: An unclear goal
- **WHEN** a user opens the help next to the goals
- **THEN** it says for each goal how to reach it

### Requirement: Leaderboard by coins
The leaderboard SHALL show the coins of everybody and be sortable by them. Experience SHALL stay the default order.

#### Scenario: Who is the richest
- **WHEN** a user sorts by coins
- **THEN** places and crown follow the coins
