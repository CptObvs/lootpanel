## ADDED Requirements

### Requirement: Only while live
Points miners SHALL run only while one of their streamers is live, if their owner wants that.

#### Scenario: The last stream ends
- **WHEN** no streamer has been live for ten minutes
- **THEN** the bot stops and waits for the next stream

#### Scenario: Twitch does not answer
- **WHEN** LootPanel cannot find out who is live
- **THEN** running bots keep running
