## MODIFIED Requirements

### Requirement: One bot for points and drops
The points bot SHALL also claim drops while it watches, unless its owner turns that off. The panel SHALL name both Twitch bots after what they collect, and list the drops of both.

#### Scenario: Create a Twitch bot
- **WHEN** a user creates a bot for Twitch
- **THEN** they choose between "Points + drops" from their streamers and "Drops only" for their games

#### Scenario: The other bot exists
- **WHEN** a user with one kind of Twitch bot is about to create the other
- **THEN** the panel says that both collect drops

#### Scenario: A drop along the way
- **WHEN** the points bot claims a drop
- **THEN** the panel lists it with campaign and game, and it counts on the leaderboard
