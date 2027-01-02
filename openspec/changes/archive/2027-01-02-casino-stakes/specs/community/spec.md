## MODIFIED Requirements

### Requirement: Levels that cannot be farmed
Games, drops, points, the daily chest, being there and bets in the casino SHALL give experience, Gold Rush none. All of them SHALL only count up to a daily limit, except for the casino, where each further coin of a day SHALL bring less.

#### Scenario: Many streamers
- **WHEN** a user earns far more points in a day than others
- **THEN** only the first part of that day gives experience

#### Scenario: The first day of a games bot
- **WHEN** a new bot claims the games of the last months at once
- **THEN** three of them give experience

#### Scenario: A long evening in the casino
- **WHEN** a user has bet 100 coins on a day, and later 9,900 more
- **THEN** the first ones have brought 20 XP and all together 200, whether they have won or not

### Requirement: Sources of experience
The leaderboard SHALL show for everybody how much experience comes from games, drops, channel points, being there and the casino, and tell the user how much is missing to the next rank.

#### Scenario: Not first
- **WHEN** somebody has more experience in the chosen period
- **THEN** the user sees how much is missing to the rank above

## ADDED Requirements

### Requirement: Level in the casino
The casino SHALL show the level of the user and how much experience the next round brings. After a round, it SHALL show what was gained, and celebrate a new level.

#### Scenario: A lost round
- **WHEN** the user loses a bet
- **THEN** the experience of the round is still added to the bar
