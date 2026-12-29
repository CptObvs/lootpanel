## ADDED Requirements

### Requirement: One bot for points and drops
The points bot SHALL also claim drops while it watches, unless its owner turns that off. The panel SHALL name both Twitch bots after what they collect.

#### Scenario: Create a Twitch bot
- **WHEN** a user creates a bot for Twitch
- **THEN** they choose between "Points + drops" from their streamers and "Drops only" for their games

#### Scenario: The other bot exists
- **WHEN** a user with one kind of Twitch bot is about to create the other
- **THEN** the panel says that both collect drops

### Requirement: Drops without streamers
The drops bot SHALL look for streams with drops by itself, for the games its owner chose.

#### Scenario: No streamers needed
- **WHEN** a user creates a drops bot
- **THEN** the panel does not ask for streamers
