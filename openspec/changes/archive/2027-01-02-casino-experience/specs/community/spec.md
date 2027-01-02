## MODIFIED Requirements

### Requirement: Levels that cannot be farmed
Games, drops, points, the daily chest, being there and rounds in the casino SHALL give experience, Gold Rush none. All of them SHALL only count up to a daily limit. For the casino, neither the bet nor the result SHALL matter.

#### Scenario: Many streamers
- **WHEN** a user earns far more points in a day than others
- **THEN** only the first part of that day gives experience

#### Scenario: The first day of a games bot
- **WHEN** a new bot claims the games of the last months at once
- **THEN** three of them give experience

#### Scenario: A long evening in the casino
- **WHEN** a user plays 50 rounds in a day
- **THEN** the first ten bring 2 XP each

### Requirement: Sources of experience
The leaderboard SHALL show for everybody how much experience comes from games, drops, channel points, and being there or playing, and tell the user how much is missing to the next rank.

#### Scenario: Not first
- **WHEN** somebody has more experience in the chosen period
- **THEN** the user sees how much is missing to the rank above
