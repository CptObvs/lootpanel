## ADDED Requirements

### Requirement: Lightweight miner
Owners of a points bot SHALL be able to choose a miner that needs far less memory. The panel SHALL say what it cannot do and hide the settings it ignores. The login SHALL be kept when switching to it.

#### Scenario: Saving memory
- **WHEN** an owner turns the setting on and restarts the bot
- **THEN** it collects points and drops, but does not bet, join chats or support community goals

### Requirement: New points bots rest
A new points bot SHALL only run while one of its streamers is live, until its owner changes that.

#### Scenario: Nobody is live
- **WHEN** a new points bot is on and no streamer is live
- **THEN** it has no container
