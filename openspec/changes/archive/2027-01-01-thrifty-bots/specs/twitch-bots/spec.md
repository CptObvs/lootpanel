## MODIFIED Requirements

### Requirement: Drops without streamers
The drops bot SHALL look for streams with drops by itself, for the games its owner chose. While there is nothing to collect for them, it SHALL stop and look again every two hours.

#### Scenario: No streamers needed
- **WHEN** a user creates a drops bot
- **THEN** the panel does not ask for streamers

#### Scenario: Nothing to collect
- **WHEN** no chosen game has drops
- **THEN** the bot sleeps, and the panel still says why
